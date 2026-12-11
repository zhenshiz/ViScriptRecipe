package com.viscript_recipe.recipe;

import com.viscript_recipe.Config;
import com.viscript_recipe.ViScriptRecipe;
import com.viscript_recipe.data.NativeRecipeData;
import com.viscript_recipe.data.RecipeEntry;
import com.viscript_recipe.data.RecipeEditorTypes;
import net.neoforged.neoforge.common.conditions.ICondition;
import com.viscript_recipe.network.RecipeDeltaSnapshot;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public final class RecipeOverrideManager {
    private static final int MAX_DELTA_RECIPE_CHANGES = 256;
    private static final int DELTA_FULL_RELOAD_RATIO = 5;
    private static final Object LOCK = new Object();
    private static final Map<RecipeManager, ManagerState> MANAGER_STATES = new WeakHashMap<>();
    private static LinkedHashMap<ResourceLocation, ResourceLocation> lastAppliedRecipeTypes = new LinkedHashMap<>();
    private static ApplyResult lastResult = ApplyResult.empty();

    private RecipeOverrideManager() {
    }

    public static ApplyResult apply(RecipeManager recipeManager, HolderLookup.Provider provider) {
        return apply(recipeManager, provider, null);
    }

    public static ApplyResult apply(RecipeManager recipeManager, HolderLookup.Provider provider, @Nullable ResourceManager resourceManager) {
        return apply(recipeManager, provider, resourceManager, null);
    }

    public static ApplyResult apply(RecipeManager recipeManager, HolderLookup.Provider provider,
                                    @Nullable ResourceManager resourceManager, @Nullable ICondition.IContext reloadTags) {
        synchronized (LOCK) {
            var state = stateFor(recipeManager);
            state.baseRecipes = snapshot(recipeManager.getRecipes());
            return applyOverrides(recipeManager, provider, state, resourceManager, reloadTags);
        }
    }

    public static ApplyResult reload(RecipeManager recipeManager, HolderLookup.Provider provider) {
        return reload(recipeManager, provider, null);
    }

    public static ApplyResult reload(RecipeManager recipeManager, HolderLookup.Provider provider, @Nullable ResourceManager resourceManager) {
        synchronized (LOCK) {
            var state = stateFor(recipeManager);
            if (state.baseRecipes == null) {
                state.baseRecipes = snapshot(recipeManager.getRecipes());
            }
            var result = applyOverrides(recipeManager, provider, state, resourceManager, null);
            RecipeCompatibility.afterServerReload(recipeManager);
            return result;
        }
    }

    public static DeltaReloadResult reloadDelta(RecipeManager recipeManager, HolderLookup.Provider provider) {
        return reloadDelta(recipeManager, provider, null);
    }

    public static DeltaReloadResult reloadDelta(
            RecipeManager recipeManager,
            HolderLookup.Provider provider,
            @Nullable ResourceManager resourceManager
    ) {
        synchronized (LOCK) {
            var state = stateFor(recipeManager);
            if (state.baseRecipes == null) {
                state.baseRecipes = snapshot(recipeManager.getRecipes());
            }

            var oldRecipes = snapshot(recipeManager.getRecipes());
            var previouslyModified = state.modifiedIds();
            var oldShowcaseOnly = state.showcaseOnly;
            var baseRevision = state.revision;
            var result = applyOverrides(recipeManager, provider, state, resourceManager, null);
            RecipeCompatibility.afterServerReload(recipeManager);

            RecipeDeltaSnapshot delta;
            try {
                delta = createDeltaSnapshot(
                        provider,
                        baseRevision,
                        recipeManager,
                        state,
                        oldRecipes,
                        previouslyModified
                );
            } catch (RuntimeException | LinkageError e) {
                ViScriptRecipe.LOGGER.warn("Failed to encode recipe delta; falling back to a full recipe sync", e);
                return new DeltaReloadResult(result, null, DeltaFallbackReason.ENCODING_FAILED);
            }

            if (oldShowcaseOnly || state.showcaseOnly) {
                return new DeltaReloadResult(result, delta, DeltaFallbackReason.SHOWCASE_MODE);
            }
            var changed = delta.changedRecipeCount();
            var tooManyAbsolute = changed > MAX_DELTA_RECIPE_CHANGES;
            var tooManyRelative = changed > 32
                    && changed * DELTA_FULL_RELOAD_RATIO > Math.max(1, result.resultRecipeCount());
            if (tooManyAbsolute || tooManyRelative) {
                return new DeltaReloadResult(result, delta, DeltaFallbackReason.TOO_MANY_CHANGES);
            }
            return new DeltaReloadResult(result, delta, null);
        }
    }

    public static RecipeDeltaSnapshot createBaseline(
            RecipeManager recipeManager,
            HolderLookup.Provider provider
    ) {
        synchronized (LOCK) {
            var state = stateFor(recipeManager);
            if (state.baseRecipes == null) {
                state.baseRecipes = snapshot(recipeManager.getRecipes());
            }
            return new RecipeDeltaSnapshot(
                    state.revision,
                    state.revision,
                    true,
                    state.showcaseOnly,
                    state.jeiEditorButton,
                    List.of(),
                    List.of(),
                    state.managedRecipeTypes,
                    state.recipeTypeHints
            );
        }
    }

    public static ApplyResult getLastResult() {
        synchronized (LOCK) {
            return lastResult;
        }
    }

    public static List<ResourceLocation> recipeIdsForEditorType(ResourceLocation type) {
        synchronized (LOCK) {
            return lastAppliedRecipeTypes.entrySet()
                    .stream()
                    .filter(entry -> Objects.equals(entry.getValue(), type))
                    .map(Map.Entry::getKey)
                    .toList();
        }
    }

    private static ApplyResult applyOverrides(
            RecipeManager recipeManager,
            HolderLookup.Provider provider,
            ManagerState state,
            @Nullable ResourceManager resourceManager,
            @Nullable ICondition.IContext reloadTags
    ) {
        var base = state.baseRecipes == null
                ? new LinkedHashMap<ResourceLocation, RecipeHolder<?>>()
                : state.baseRecipes;
        var loadedFiles = RecipeFileLoader.loadAll(provider);
        boolean showcaseOnly = Config.SHOWCASE_ONLY_VISCRIPT_RECIPES.get();
        var recipes = showcaseOnly ? new LinkedHashMap<ResourceLocation, RecipeHolder<?>>() : new LinkedHashMap<>(base);
        var changesByFile = new TreeMap<String, Map<ResourceLocation, RecipeHolder<?>>>();
        var managedEntries = new LinkedHashMap<ResourceLocation, RecipeEntry>();
        var sourceEntries = new HashMap<ResourceLocation, Map<String, Integer>>();

        int entries = 0;
        int enabled = 0;
        int applied = 0;
        int skipped = 0;
        int failed = 0;
        for (var loaded : loadedFiles) {
            var file = loaded.file();
            if (file == null) {
                continue;
            }
            var changes = new LinkedHashMap<ResourceLocation, RecipeHolder<?>>();
            changesByFile.put(loaded.relativePath(), changes);
            for (var rule : file.getRemovalRules()) {
                entries++;
                if (!rule.isEnabled()) {
                    skipped++;
                    continue;
                }
                enabled++;
                try {
                    var matches = rule.compile(provider, reloadTags);
                    boolean matched = false;
                    for (var holder : recipes.values()) {
                        if (matches.test(holder)) {
                            changes.put(holder.id(), null);
                            matched = true;
                        }
                    }
                    if (matched) applied++;
                    else skipped++;
                } catch (IllegalArgumentException error) {
                    ViScriptRecipe.LOGGER.warn("Skipping removal rule in {}: {}", loaded.relativePath(), error.getMessage());
                    failed++;
                }
            }
            // 同一文件内的各条规则都匹配文件写入前的配方集合。
            changes.keySet().forEach(id -> {
                recipes.remove(id);
                managedEntries.remove(id);
            });
            for (int index = 0; index < file.getEntries().size(); index++) {
                var entry = file.getEntries().get(index);
                entries++;
                if (!entry.isEnabled()) {
                    skipped++;
                    continue;
                }
                enabled++;
                var entryResult = applyEntry(
                        loaded.relativePath(),
                        entry,
                        provider,
                        reloadTags,
                        recipes,
                        managedEntries,
                        changes
                );
                switch (entryResult) {
                    case APPLIED -> {
                        applied++;
                        sourceEntries.computeIfAbsent(entry.getRecipeId(), ignored -> new LinkedHashMap<>())
                                .put(loaded.relativePath(), index);
                    }
                    case SKIPPED -> skipped++;
                    case FAILED -> failed++;
                }
            }
        }

        recipeManager.replaceRecipes(recipes.values());
        RecipeCompatibility.afterServerApply(recipeManager, resourceManager);
        var managedRecipeTypes = new LinkedHashMap<ResourceLocation, ResourceLocation>();
        var importSources = new IdentityHashMap<RecipeHolder<?>, RecipeEntry>();
        managedEntries.forEach((id, entry) -> {
            managedRecipeTypes.put(id, entry.getType());
            importSources.put(recipes.get(id), entry);
        });
        state.importSources = importSources;
        lastAppliedRecipeTypes = managedRecipeTypes;
        state.changesByFile = changesByFile;
        sourceEntries.keySet().retainAll(managedRecipeTypes.keySet());
        state.sourceEntries = sourceEntries;
        state.managedRecipeTypes = managedRecipeTypes;
        state.recipeTypeHints = buildRecipeTypeHints(base, recipes, state.modifiedIds());
        state.showcaseOnly = showcaseOnly;
        state.jeiEditorButton = Config.JEI_EDITOR_BUTTON.get();
        state.revision++;
        lastResult = new ApplyResult(
                loadedFiles.size(),
                entries,
                enabled,
                applied,
                skipped,
                failed,
                base.size(),
                recipes.size()
        );
        ViScriptRecipe.LOGGER.info(
                "Reloaded ViScriptRecipe overrides: {} files, {} entries, {} enabled, {} applied, {} skipped, {} failed",
                lastResult.fileCount(),
                lastResult.entryCount(),
                lastResult.enabledEntryCount(),
                lastResult.appliedEntryCount(),
                lastResult.skippedEntryCount(),
                lastResult.failedEntryCount()
        );
        if (showcaseOnly) {
            ViScriptRecipe.LOGGER.info(
                    "ViScriptRecipe showcase recipe mode is enabled: cleared {} base recipes before applying .recipe files",
                    base.size()
            );
        }
        return lastResult;
    }

    private static LinkedHashMap<ResourceLocation, RecipeHolder<?>> snapshot(Collection<RecipeHolder<?>> recipes) {
        var snapshot = new LinkedHashMap<ResourceLocation, RecipeHolder<?>>();
        for (var holder : recipes) {
            snapshot.put(holder.id(), holder);
        }
        return snapshot;
    }

    private static ManagerState stateFor(RecipeManager recipeManager) {
        return MANAGER_STATES.computeIfAbsent(recipeManager, ignored -> new ManagerState());
    }

    private static RecipeDeltaSnapshot createDeltaSnapshot(
            HolderLookup.Provider provider,
            long baseRevision,
            RecipeManager recipeManager,
            ManagerState state,
            Map<ResourceLocation, RecipeHolder<?>> oldRecipes,
            Set<ResourceLocation> previouslyModified
    ) {
        var currentRecipes = snapshot(recipeManager.getRecipes());
        var affectedIds = state.modifiedIds();
        affectedIds.addAll(previouslyModified);

        var removed = new ArrayList<ResourceLocation>();
        var upserted = new ArrayList<RecipeHolder<?>>();
        for (var id : affectedIds) {
            var oldHolder = oldRecipes.get(id);
            var newHolder = currentRecipes.get(id);
            if (oldHolder == null && newHolder == null) {
                continue;
            }
            if (newHolder == null) {
                removed.add(id);
                continue;
            }
            if (oldHolder == null || !sameRecipe(provider, oldHolder, newHolder)) {
                upserted.add(newHolder);
            }
        }

        return new RecipeDeltaSnapshot(
                baseRevision,
                state.revision,
                false,
                state.showcaseOnly,
                state.jeiEditorButton,
                removed,
                upserted,
                state.managedRecipeTypes,
                state.recipeTypeHints
        );
    }

    private static boolean sameRecipe(
            HolderLookup.Provider provider,
            RecipeHolder<?> left,
            RecipeHolder<?> right
    ) {
        Tag leftTag = RecipeDeltaSnapshot.encodeRecipe(provider, left);
        Tag rightTag = RecipeDeltaSnapshot.encodeRecipe(provider, right);
        return leftTag.equals(rightTag);
    }

    private static LinkedHashMap<ResourceLocation, ResourceLocation> buildRecipeTypeHints(
            Map<ResourceLocation, RecipeHolder<?>> base,
            Map<ResourceLocation, RecipeHolder<?>> recipes,
            Collection<ResourceLocation> managedRecipeIds
    ) {
        var hints = new LinkedHashMap<ResourceLocation, ResourceLocation>();
        for (var id : managedRecipeIds) {
            var holder = recipes.get(id);
            if (holder == null) {
                holder = base.get(id);
            }
            if (holder == null) {
                continue;
            }
            var recipeTypeId = BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
            if (recipeTypeId != null) {
                hints.put(id, recipeTypeId);
            }
        }
        return hints;
    }

    private static ApplyEntryResult applyEntry(
            String source,
            RecipeEntry entry,
            HolderLookup.Provider provider,
            @Nullable ICondition.IContext reloadTags,
            LinkedHashMap<ResourceLocation, RecipeHolder<?>> recipes,
            Map<ResourceLocation, RecipeEntry> managedEntries,
            Map<ResourceLocation, RecipeHolder<?>> changes
    ) {
        if (entry.getRecipeId() == null) {
            ViScriptRecipe.LOGGER.warn("Skipping recipe entry with empty id in {}", source);
            return ApplyEntryResult.FAILED;
        }
        var id = entry.getRecipeId();
        if (RecipeEditorTypes.get(entry.getType()).isEmpty()) {
            ViScriptRecipe.LOGGER.warn("Skipping recipe override {} from {} because editor type {} is unavailable", id, source, entry.getType());
            return ApplyEntryResult.SKIPPED;
        }
        try {
            var recipe = entry.getData() instanceof NativeRecipeData nativeData
                    ? nativeData.compile(provider, reloadTags) : entry.compile(provider);
            if (recipe == null) {
                ViScriptRecipe.LOGGER.warn("Recipe override {} compiled no recipe for {}", source, id);
                return ApplyEntryResult.FAILED;
            }
            var holder = new RecipeHolder<>(id, recipe);
            recipes.put(id, holder);
            changes.put(id, holder);
            managedEntries.put(id, entry);
            return ApplyEntryResult.APPLIED;
        } catch (Exception | LinkageError e) {
            ViScriptRecipe.LOGGER.error("Failed to apply recipe override {} from {}", id, source, e);
            return ApplyEntryResult.FAILED;
        }
    }

    /**
     * 取得指定文件执行删除规则前的配方。未命名草稿按排在最后的文件预览。
     *
     * @param manager 当前服务端配方管理器
     * @param path 相对于配方目录的路径，空字符串表示未命名草稿
     * @return 上次应用时该文件可见的配方集合
     */
    public static Collection<RecipeHolder<?>> recipesBeforeFile(RecipeManager manager, String path) {
        synchronized (LOCK) {
            var state = stateFor(manager);
            if (path.isEmpty() || state.baseRecipes == null) return List.copyOf(manager.getRecipes());
            var before = state.showcaseOnly ? new LinkedHashMap<ResourceLocation, RecipeHolder<?>>()
                    : new LinkedHashMap<>(state.baseRecipes);
            for (var changes : state.changesByFile.headMap(path, false).values()) {
                changes.forEach((id, recipe) -> {
                    if (recipe == null) before.remove(id);
                    else before.put(id, recipe);
                });
            }
            return before.values();
        }
    }

    /**
     * 按加载顺序列出为当前配方成功写入过条目的文件及各自最后生效的条目下标。
     *
     * @param manager 当前服务端配方管理器
     * @param id 游戏内配方 ID
     * @return 只读的相对路径到条目下标映射，配方已删除或入口关闭时为空
     */
    public static Map<String, Integer> editorSources(RecipeManager manager, ResourceLocation id) {
        synchronized (LOCK) {
            var state = stateFor(manager);
            if (!state.jeiEditorButton) return Map.of();
            return Collections.unmodifiableMap(state.sourceEntries.getOrDefault(id, Map.of()));
        }
    }

    /**
     * 检查当前配方实例是否来自已生效的工程条目。
     *
     * @param manager 服务端配方管理器
     * @param holder 当前加载的配方
     * @return 能否从原工程数据导入
     */
    public static boolean hasImportSource(RecipeManager manager, RecipeHolder<?> holder) {
        synchronized (LOCK) {
            var state = MANAGER_STATES.get(manager);
            return state != null && state.importSources.containsKey(holder);
        }
    }

    /**
     * 复制该配方当前生效的工程条目，保留共用一个游戏序列化器的工作站和编辑设置。
     *
     * @param manager 服务端配方管理器
     * @param holder 当前加载的配方
     * @param provider 工程数据引用的注册表
     * @return 可独立编辑的条目，其他来源或已被替换的实例返回 {@code null}
     */
    public static @Nullable RecipeEntry copyImportSource(RecipeManager manager, RecipeHolder<?> holder, HolderLookup.Provider provider) {
        synchronized (LOCK) {
            var state = MANAGER_STATES.get(manager);
            var entry = state == null ? null : state.importSources.get(holder);
            return entry == null ? null : entry.copy(provider);
        }
    }

    private enum ApplyEntryResult {
        APPLIED,
        SKIPPED,
        FAILED
    }

    public enum DeltaFallbackReason {
        SHOWCASE_MODE("commands.viscript_recipe.reload.delta.fallback.showcase_mode"),
        TOO_MANY_CHANGES("commands.viscript_recipe.reload.delta.fallback.too_many_changes"),
        ENCODING_FAILED("commands.viscript_recipe.reload.delta.fallback.encoding_failed");

        private final String translationKey;

        DeltaFallbackReason(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public record DeltaReloadResult(
            ApplyResult applyResult,
            @Nullable RecipeDeltaSnapshot delta,
            @Nullable DeltaFallbackReason fallbackReason
    ) {
        public boolean requiresFullSync() {
            return fallbackReason != null || delta == null;
        }
    }

    public record ApplyResult(
            int fileCount,
            int entryCount,
            int enabledEntryCount,
            int appliedEntryCount,
            int skippedEntryCount,
            int failedEntryCount,
            int baseRecipeCount,
            int resultRecipeCount
    ) {
        public static ApplyResult empty() {
            return new ApplyResult(0, 0, 0, 0, 0, 0, 0, 0);
        }
    }

    private static final class ManagerState {
        private Map<RecipeHolder<?>, RecipeEntry> importSources = Map.of();
        @Nullable
        private LinkedHashMap<ResourceLocation, RecipeHolder<?>> baseRecipes;
        private LinkedHashMap<ResourceLocation, ResourceLocation> managedRecipeTypes = new LinkedHashMap<>();
        private LinkedHashMap<ResourceLocation, ResourceLocation> recipeTypeHints = new LinkedHashMap<>();
        // 每个文件只保留实际写入的配方与删除的 ID，供增量同步及编辑器预览共用。
        private NavigableMap<String, Map<ResourceLocation, RecipeHolder<?>>> changesByFile = new TreeMap<>();

        private Set<ResourceLocation> modifiedIds() {
            var ids = new LinkedHashSet<ResourceLocation>();
            changesByFile.values().forEach(changes -> ids.addAll(changes.keySet()));
            return ids;
        }

        private boolean showcaseOnly;
        private boolean jeiEditorButton;
        private Map<ResourceLocation, Map<String, Integer>> sourceEntries = Map.of();
        private long revision;
    }
}
