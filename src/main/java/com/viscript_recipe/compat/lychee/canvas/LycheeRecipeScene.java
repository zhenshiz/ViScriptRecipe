package com.viscript_recipe.compat.lychee.canvas;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.Recipe;
import snownee.lychee.client.core.post.PostActionRenderer;
import snownee.lychee.client.gui.AllGuiTextures;
import snownee.lychee.client.gui.ScreenElement;
import snownee.lychee.core.def.BlockPredicateHelper;
import snownee.lychee.core.post.PostAction;
import snownee.lychee.core.recipe.BlockKeyRecipe;
import snownee.lychee.core.recipe.ILycheeRecipe;
import snownee.lychee.util.CommonProxy;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * 1.20.1 的配方场景。
 *
 * <p>Lychee 5.2.1 没有 1.21 的 recipe viewer 抽象，JEI/REI 分类又绑定各自的 GUI 框架，
 * 因此这里按原生分类的槽位约定重新排版输入、动作和目标方块，渲染仍复用 Lychee 的
 * {@link PostActionRenderer} 与 {@link AllGuiTextures}。
 */
final class LycheeRecipeScene extends UIElement {
    static final int SLOT = 18;
    private static final int COLUMNS = 3;

    enum Skin {
        NORMAL, CHANCE, CATALYST
    }

    private final Consumer<String> editSection;

    LycheeRecipeScene(String type, Recipe<?> recipe, int inputCount, int actionCount,
                      IntFunction<UIElement> input, IntFunction<UIElement> action, Consumer<String> editSection) {
        this.editSection = editSection;

        int visibleInputs = Math.min(inputCount, 9);
        int visibleActions = Math.min(actionCount, 9);
        int inputRows = rows(visibleInputs);
        int actionRows = rows(visibleActions);
        int bodyRows = Math.max(1, Math.max(inputRows, actionRows));
        int width = COLUMNS * SLOT * 2 + 70;
        int height = 26 + bodyRows * SLOT;
        setId("lychee_scene");
        layout(l -> l.width(width).height(height).flexShrink(0));

        addTargets(recipe);

        int inputTop = height - inputRows * SLOT - 3;
        for (int i = 0; i < visibleInputs; i++) {
            var slot = input.apply(i);
            slot.setId("lychee_scene_input_" + i);
            addChild(at(slot, 17 + (i % COLUMNS) * SLOT, inputTop + (i / COLUMNS) * SLOT, SLOT, SLOT));
        }
        int actionTop = height - actionRows * SLOT - 3;
        for (int i = 0; i < visibleActions; i++) {
            var slot = action.apply(i);
            addChild(at(slot, width - 17 - COLUMNS * SLOT + (i % COLUMNS) * SLOT,
                    actionTop + (i / COLUMNS) * SLOT, SLOT, SLOT));
        }
        addChild(at(arrow(), width / 2 - 11, height / 2 - 8, 22, 16));
    }

    private static int rows(int count) {
        return Math.max(1, (count + COLUMNS - 1) / COLUMNS);
    }

    private void addTargets(Recipe<?> recipe) {
        if (!(recipe instanceof ILycheeRecipe<?> lychee)) {
            return;
        }
        var predicates = new ArrayList<BlockPredicate>();
        if (lychee instanceof BlockKeyRecipe<?> blockKey) {
            predicates.add(blockKey.getBlock());
        }
        if (recipe instanceof snownee.lychee.block_crushing.BlockCrushingRecipe crushing) {
            predicates.add(crushing.getLandingBlock());
        }
        if (recipe instanceof snownee.lychee.dripstone_dripping.DripstoneRecipe dripstone) {
            predicates.add(dripstone.getSourceBlock());
        }
        int index = 0;
        for (BlockPredicate predicate : predicates) {
            if (predicate == null || predicate == BlockPredicate.ANY) {
                continue;
            }
            var stacks = BlockPredicateHelper.getMatchedItemStacks(predicate);
            if (stacks.isEmpty()) {
                continue;
            }
            var stack = stacks.get(0).copyWithCount(1);
            var icon = new UIElement().layout(l -> l.width(SLOT).height(SLOT))
                    .style(s -> s.backgroundTexture(new ItemStackTexture(stack)));
            var tips = new ArrayList<>(BlockPredicateHelper.getTooltips(
                    BlockPredicateHelper.anyBlockState(predicate), predicate));
            tips.add(Component.translatable("viscript_recipe.editor.lychee.click_to_edit"));
            icon.style(s -> s.tooltips(tips.toArray(Component[]::new)));
            icon.addEventListener(UIEvents.MOUSE_DOWN, event -> {
                if (event.button == 0) {
                    editSection.accept("targets");
                    event.stopPropagation();
                }
            });
            addChild(at(icon, 12 + index * (SLOT + 2), 3, SLOT, SLOT));
            index++;
        }
    }

    static UIElement at(UIElement element, float x, float y, float width, float height) {
        return element.layout(l -> l.positionType(TaffyPosition.ABSOLUTE)
                .left(x).top(y).width(width).height(height));
    }

    static void skin(ItemSlot slot, Skin type) {
        slot.layout(l -> l.paddingAll(1));
        slot.slotStyle(s -> s.slotOverlay(IGuiTexture.EMPTY));
        slot.style(s -> s.backgroundTexture(slotTexture(type)));
    }

    static Skin skinOf(PostAction action) {
        return action.showingConditionsCount() > 0 ? Skin.CHANCE : Skin.NORMAL;
    }

    static SpriteTexture slotTexture(Skin type) {
        AllGuiTextures texture = switch (type) {
            case CHANCE -> AllGuiTextures.JEI_CHANCE_SLOT;
            case CATALYST -> AllGuiTextures.JEI_CATALYST_SLOT;
            default -> AllGuiTextures.JEI_SLOT;
        };
        return SpriteTexture.of(texture.location).setSprite(texture.startX, texture.startY, texture.width, texture.height);
    }

    static UIElement arrow() {
        var texture = AllGuiTextures.JEI_ARROW;
        return new UIElement().layout(l -> l.width(22).height(16))
                .style(s -> s.backgroundTexture(SpriteTexture.of(texture.location)
                        .setSprite(texture.startX, texture.startY, texture.width, texture.height)));
    }

    static UIElement actionIcon(PostAction displayed, List<Component> tooltips, Runnable click) {
        ScreenElement icon = (graphics, x, y) -> PostActionRenderer.of(displayed).render(displayed, graphics, x, y);
        var view = new UIElement() {
            @Override
            public void drawBackgroundAdditional(GUIContext context) {
                super.drawBackgroundAdditional(context);
                var graphics = context.graphics;
                graphics.flush();
                graphics.pose().pushPose();
                graphics.pose().translate(getPositionX(), getPositionY(), 0);
                icon.render(graphics, 0, 0);
                graphics.flush();
                graphics.pose().popPose();
            }
        };
        view.style(s -> s.tooltips(tooltips.toArray(Component[]::new)));
        view.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button == 0) {
                click.run();
                event.stopPropagation();
            }
        });
        return view;
    }

    static PostAction displayedAction(PostAction action) {
        var candidates = new ArrayList<PostAction>();
        collectActionIcons(action, candidates);
        return CommonProxy.getCycledItem(candidates, action, 1000);
    }

    private static void collectActionIcons(PostAction action, List<PostAction> icons) {
        if (action.isHidden()) {
            return;
        }
        if (action instanceof snownee.lychee.core.post.CompoundAction compound) {
            compound.getChildActions().forEach(child -> collectActionIcons(child, icons));
        } else {
            icons.add(action);
        }
    }
}
