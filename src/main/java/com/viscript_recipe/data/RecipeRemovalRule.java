package com.viscript_recipe.data;

import com.lowdragmc.lowdraglib2.syncdata.IPersistedSerializable;
import com.lowdragmc.lowdraglib2.syncdata.annotation.Persisted;
import com.viscript_recipe.ViScriptRecipe;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

/** 匹配同时满足全部条件的原生配方。 */
@Getter
@Setter
@Accessors(chain = true)
public class RecipeRemovalRule implements IPersistedSerializable {
    @Persisted private boolean enabled = true;
    @Persisted private List<Condition> conditions = new ArrayList<>();

    public enum Kind implements ITranslated {
        ID, NAMESPACE, ID_REGEX, TYPE, INPUT, OUTPUT, GROUP;

        @Override
        public String translatePrefix() { return "viscript_recipe.rules.kind."; }
    }

    @Getter
    @Setter
    @Accessors(chain = true)
    public static class Condition implements IPersistedSerializable {
        @Persisted private Kind kind = Kind.ID;
        @Persisted private String value = "";
        @Persisted private boolean negated;
    }

    /**
     * 编译当前条件，对完整配方 ID 的正则使用子串查找。
     *
     * @param provider 当前配方使用的注册表
     * @param reloadTags 数据包应用阶段尚未绑定的标签上下文，平时为 <code>null</code>
     * @return 对单条配方求值的谓词
     * @throws IllegalArgumentException 条件为空、格式错误或引用的物品、标签或类型不可用时
     */
    public Predicate<RecipeHolder<?>> compile(HolderLookup.Provider provider, @Nullable ICondition.IContext reloadTags) {
        if (conditions.isEmpty()) throw invalid("no_conditions");
        var checks = new ArrayList<Predicate<RecipeHolder<?>>>();
        for (var condition : conditions) {
            if (condition == null || condition.getKind() == null) throw invalid("unknown_kind");
            var value = condition.getValue() == null ? "" : condition.getValue().trim();
            if (value.isEmpty()) throw invalid("no_value");
            Predicate<RecipeHolder<?>> check = switch (condition.getKind()) {
                case ID -> {
                    var id = parseId(value);
                    yield holder -> holder.id().equals(id);
                }
                case NAMESPACE -> {
                    if (!RecipeFile.isValidRecipeNamespace(value)) throw invalid("invalid_namespace", value);
                    yield holder -> holder.id().getNamespace().equals(value);
                }
                case ID_REGEX -> {
                    try {
                        var pattern = Pattern.compile(value);
                        yield holder -> pattern.matcher(holder.id().toString()).find();
                    } catch (PatternSyntaxException error) {
                        throw invalid("invalid_regex", error.getDescription());
                    }
                }
                case TYPE -> {
                    var id = parseId(value);
                    var serializer = BuiltInRegistries.RECIPE_SERIALIZER.getOptional(id)
                            .orElseThrow(() -> invalid("unknown_type", id));
                    yield holder -> holder.value().getSerializer() == serializer;
                }
                case GROUP -> holder -> value.equals(holder.value().getGroup());
                case INPUT, OUTPUT -> itemCondition(condition, value, provider, reloadTags);
            };
            checks.add(condition.isNegated() ? check.negate() : check);
        }
        return holder -> {
            try {
                for (var check : checks) if (!check.test(holder)) return false;
                return true;
            } catch (RuntimeException | LinkageError error) {
                // 部分模组的动态配方不提供通用展示数据，取反条件也应跳过读取失败的条目。
                ViScriptRecipe.LOGGER.debug("Cannot inspect recipe {} for removal", holder.id(), error);
                return false;
            }
        };
    }

    private static Predicate<RecipeHolder<?>> itemCondition(Condition condition, String value,
                                                            HolderLookup.Provider provider, @Nullable ICondition.IContext tags) {
        Set<Item> wanted;
        if (value.startsWith("#")) {
            var key = TagKey.create(Registries.ITEM, parseId(value.substring(1)));
            var members = tagItems(key, tags);
            if (members == null) throw invalid("unknown_tag", value);
            wanted = members;
        } else {
            var id = parseId(value);
            wanted = Set.of(BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> invalid("unknown_item", id)));
        }
        if (condition.getKind() == Kind.OUTPUT) {
            return holder -> {
                var result = holder.value().getResultItem(provider);
                return !result.isEmpty() && wanted.contains(result.getItem());
            };
        }
        var matchingTags = new HashMap<TagKey<Item>, Boolean>();
        return holder -> {
            for (var ingredient : holder.value().getIngredients()) {
                if (matchesIngredient(ingredient, wanted, tags, matchingTags)) return true;
            }
            return false;
        };
    }

    private static boolean matchesIngredient(Ingredient ingredient, Set<Item> wanted, @Nullable ICondition.IContext tags,
                                             Map<TagKey<Item>, Boolean> matchingTags) {
        if (ingredient.isCustom()) {
            var custom = ingredient.getCustomIngredient();
            if (custom instanceof CompoundIngredient compound) {
                return compound.children().stream().anyMatch(child -> matchesIngredient(child, wanted, tags, matchingTags));
            }
            try (var stacks = custom.getItems()) {
                return stacks.anyMatch(stack -> !stack.isEmpty() && wanted.contains(stack.getItem()));
            }
        }
        for (var entry : ingredient.getValues()) {
            if (entry instanceof Ingredient.ItemValue item && wanted.contains(item.item().getItem())) return true;
            if (entry instanceof Ingredient.TagValue tag && matchingTags.computeIfAbsent(tag.tag(), key -> {
                var members = tagItems(key, tags);
                return members != null && !Collections.disjoint(wanted, members);
            })) return true;
        }
        return false;
    }

    @Nullable
    private static Set<Item> tagItems(TagKey<Item> key, @Nullable ICondition.IContext tags) {
        if (tags != null && tags != ICondition.IContext.EMPTY) {
            var members = tags.getAllTags(Registries.ITEM).get(key.location());
            return members == null ? null : members.stream().map(Holder::value).collect(Collectors.toSet());
        }
        return BuiltInRegistries.ITEM.getTag(key)
                .map(members -> members.stream().map(Holder::value).collect(Collectors.toSet())).orElse(null);
    }

    private static ResourceLocation parseId(String value) {
        var id = ResourceLocation.tryParse(value);
        if (id == null || id.getPath().isEmpty()) throw invalid("invalid_id", value);
        return id;
    }

    private static IllegalArgumentException invalid(String message, Object... args) {
        return new IllegalArgumentException(Component.translatable("viscript_recipe.rules." + message, args).getString());
    }
}
