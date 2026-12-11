package com.viscript_recipe.compat.extendedae.canvas;

import com.glodblock.github.extendedae.recipe.CrystalFixerRecipe;
import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.SupplierDataSource;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.FluidSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.viscript_recipe.ViScriptRecipe;
import com.viscript_recipe.compat.ae2.canvas.Ae2CanvasFactory;
import com.viscript_recipe.compat.extendedae.ExtendedAeRecipeFactory;
import com.viscript_recipe.compat.extendedae.data.ExtendedAeRecipeData;
import com.viscript_recipe.compat.extendedae.data.ExtendedAeRecipeData.ItemInput;
import com.viscript_recipe.compat.jei.extendedae.ExtendedAeJeiCanvas;
import com.viscript_recipe.data.FluidIngredientData;
import com.viscript_recipe.data.IngredientValueKind;
import com.viscript_recipe.data.NativeIngredientData;
import com.viscript_recipe.data.RecipeEntry;
import com.viscript_recipe.data.RecipeIngredient;
import com.viscript_recipe.gui.canvas.FluidRecipeCanvas;
import com.viscript_recipe.gui.editor.RecipeEditorUi;
import com.viscript_recipe.gui.editor.SlotSelection;
import com.viscript_recipe.gui.views.NavigationView;
import com.viscript_recipe.gui.views.PropertiesView;
import net.minecraft.Util;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

import static com.viscript_recipe.compat.extendedae.ExtendedAeRecipeEditorTypes.*;

/** 在 ExtendedAE 的 JEI 槽位上复用 VSR 的材料、产物和流体编辑控件。 */
public final class ExtendedAeRecipeCanvas extends FluidRecipeCanvas<ExtendedAeRecipeData> {
    private final List<ItemInput> inputs = new ArrayList<>();
    private final RecipeIngredient[] displayed = new RecipeIngredient[ASSEMBLER_SLOTS];
    private ExtendedAeJeiCanvas preview;
    private Label fallbackChance;
    private boolean loaded;

    public ExtendedAeRecipeCanvas(NavigationView navigation, RecipeEntry entry) {
        super(navigation, entry);
    }

    @Override
    public UIElement createCanvas() {
        loaded = false;
        preview = null;
        fallbackChance = null;
        inputs.clear();
        int slots = assembler() ? ASSEMBLER_SLOTS : 1;
        for (int index = 0; index < slots; index++) {
            inputs.add(index < getData().getItems().size() ? getData().getItems().get(index) : new ItemInput());
        }

        var panelBounds = switch (entry.getType().getPath()) {
            case "crystal_assembler" -> new Rect2i(23, 19, 135, 58);
            case "crystal_fixer" -> new Rect2i(0, 0, 114, 63);
            default -> new Rect2i(43, 32, 94, 26);
        };
        int width = panelBounds.getWidth();
        int height = panelBounds.getHeight();
        var panel = Ae2CanvasFactory.panel("extendedae_canvas", width, height);
        if (ViScriptRecipe.isModLoaded("jei")) {
            preview = new ExtendedAeJeiCanvas();
            updateChance();
            panel.addChild(Ae2CanvasFactory.at(preview, 0, 0, width, height));
        }
        if (preview == null || !preview.isAvailable()) {
            String file = (fixer() ? "textures/xei/" : "textures/guis/") + entry.getType().getPath() + ".png";
            panel.style(s -> s.backgroundTexture(SpriteTexture.of(ResourceLocation.fromNamespaceAndPath("ae2", file))
                    .setSprite(panelBounds.getX(), panelBounds.getY(), width, height)));
            if (fixer()) {
                fallbackChance = Ae2CanvasFactory.label(Component.empty(), 1, 2, width - 2);
                panel.addChild(fallbackChance);
                updateChance();
            }
        }

        var itemPositions = preview == null ? List.<Rect2i>of() : preview.itemInputs();
        if (fixer()) {
            var block = previewItemSlot(() -> new ItemStack(BuiltInRegistries.BLOCK.get(getData().getInputBlock())), SlotSelection.EXTRA_ITEM);
            place(panel, block, "extendedae_block_input", itemPosition(itemPositions, 0, 1, 19));
        }
        for (int index = 0; index < slots; index++) {
            int x = fixer() ? 49 : 3 + index % 3 * 18;
            int y = fixer() ? 12 : assembler() ? 3 + index / 3 * 18 : 5;
            var slot = ingredientSlot(index);
            place(panel, slot, "extendedae_input_" + index, itemPosition(itemPositions, fixer() ? 1 : index, x, y));
        }
        var result = fixer() ? previewItemSlot(() -> getData().getResult(), SlotSelection.result(0)) : createOutputSlot(0, JEI_SLOT_SIZE);
        var output = preview == null ? null : preview.output();
        if (output == null) output = new Rect2i(assembler() ? 107 : fixer() ? 97 : 66, assembler() ? 21 : fixer() ? 19 : 5, 16, 16);
        place(panel, result, "extendedae_output", output);
        if (assembler()) placeFluid(panel);
        return Ae2CanvasFactory.centered(panel);
    }

    @Override
    public void load() {
        for (int index = 0; index < inputs.size(); index++) refreshItem(index);
        if (!fixer()) setVisualOutput(0, getData().getResult());
        if (assembler() && fluidInputSlots[0] != null) setVisualFluidInput(0, getData().getFluid());
        loaded = true;
    }

    @Override
    public void save() {
        if (!loaded) return;
        for (int index = 0; index < inputs.size(); index++) {
            if (visualIngredientSlots[index] == null) continue;
            var value = getVisualIngredient(index);
            if (!sameItem(value, displayed[index])) setItem(index, value, value.isEmpty() ? 1 : value.getCount());
        }
        getData().setItems(new ArrayList<>(inputs.stream().filter(input -> !input.isEmpty()).toList()));
        if (!fixer()) getData().setResult(getVisualOutput(0).getItem().copy());
        if (assembler() && fluidInputSlots[0] != null) getData().setFluid(getVisualFluidInput(0));
    }

    private ItemSlot ingredientSlot(int index) {
        var input = inputs.get(index);
        if (input.getIngredient().getCustomJson().isBlank()) return createIngredientSlot(index, JEI_SLOT_SIZE);

        var candidates = input.getIngredient().compile().getItems();
        return previewItemSlot(() -> candidates.length == 0 ? ItemStack.EMPTY
                : candidates[displayIndex(candidates.length)].copyWithCount(input.getAmount()), SlotSelection.ingredient(index));
    }

    private void refreshItem(int index) {
        if (visualIngredientSlots[index] == null) return;
        var input = inputs.get(index);
        loadIngredientSlot(index, input.getIngredient().getValue().copy().setCount(input.getAmount()));
        displayed[index] = getVisualIngredient(index);
    }

    private void setItem(int index, RecipeIngredient value, int amount) {
        inputs.get(index).setIngredient(new NativeIngredientData().setValue(value.copy().setCount(1))).setAmount(amount);
        refreshItem(index);
    }

    private void placeFluid(UIElement panel) {
        FluidSlot slot;
        if (getData().getNativeFluid().isBlank()) {
            var editable = createFluidInputSlot(0);
            editable.registerValueListener(fluid -> setVisualFluidInput(0, FluidIngredientData.fluid(fluid)));
            slot = editable;
        } else {
            var provider = Platform.getFrozenRegistry();
            var candidates = ExtendedAeRecipeFactory.decodeFluid(getData().getNativeFluid(), provider).getStacks();
            slot = new FluidSlot().setAllowClickFilled(false).setAllowClickDrained(false)
                    .slotStyle(style -> style.showFluidTooltips(true));
            slot.bindDataSource(SupplierDataSource.of(() -> candidates.length == 0 ? FluidStack.EMPTY
                    : candidates[displayIndex(candidates.length)].copyWithAmount(getData().getFluid().getAmount())));
            slot.addEventListener(UIEvents.MOUSE_DOWN, event -> selectSlot(SlotSelection.fluid(0)));
        }
        configureJeiOverlayFluidSlotVisual(slot);
        var bounds = preview == null ? null : preview.fluidInput();
        if (bounds == null) bounds = new Rect2i(58, 39, 16, 16);
        panel.addChild(Ae2CanvasFactory.slot(slot, "extendedae_fluid_input", bounds.getX() - 1, bounds.getY() - 1));
    }

    @Override
    public void buildIngredientProperties(UIElement content) {
        save();
        int index = selectedSlotIndex();
        var input = inputs.get(index);
        var ingredient = input.getIngredient();
        if (fixer()) content.addChild(sectionTitle(key("fuel")));
        if (ingredient.getCustomJson().isBlank()) {
            var value = ingredient.getValue();
            var kind = value.getKind() == IngredientValueKind.TAG ? IngredientValueKind.TAG : IngredientValueKind.ITEM;
            content.addChild(selector("viscript_recipe.config.ingredient.value.kind", List.of(IngredientValueKind.ITEM, IngredientValueKind.TAG),
                    kind, IngredientValueKind::displayName, selected -> {
                        setItem(index, value.copy().setKind(selected), input.getAmount());
                        reloadProperties();
                    }));
            content.addChild(kind == IngredientValueKind.TAG
                    ? PropertiesView.createItemTagConfigurator(value.getTag(), tag -> setItem(index, RecipeIngredient.tag(tag.location()), input.getAmount()))
                    : PropertiesView.removeCountConfig(PropertiesView.createItemStackConfigurator("viscript_recipe.editor.ingredient.item_slot",
                            () -> input.getIngredient().getValue().getItem(), item -> setItem(index, RecipeIngredient.item(item), input.getAmount()))));
        } else {
            content.addChildren(RecipeEditorUi.label(Component.translatable(key("preserved_ingredient"))),
                    RecipeEditorUi.textButton(Component.translatable(key("replace_ingredient")), null, event -> {
                        setItem(index, RecipeIngredient.item(Items.IRON_INGOT), input.getAmount());
                        reloadCanvas();
                        reloadProperties();
                    }));
        }
        content.addChild(field(key("amount"), RecipeEditorUi.intField(input.getAmount(), 1, Integer.MAX_VALUE, amount -> {
            input.setAmount(amount);
            refreshItem(index);
        }).setId("extendedae_item_amount")));
    }

    @Override
    public void buildFluidProperties(UIElement content) {
        if (getData().getNativeFluid().isBlank()) {
            super.buildFluidProperties(content);
            return;
        }
        var fluid = getData().getFluid();
        content.addChildren(RecipeEditorUi.label(Component.translatable(key("preserved_ingredient"))),
                intField("viscript_recipe.config.create.fluid_ingredient.amount", fluid.getAmount(), 1, Integer.MAX_VALUE, fluid::setAmount),
                RecipeEditorUi.textButton(Component.translatable(key("replace_ingredient")), null, event -> {
                    getData().setNativeFluid("").setFluid(FluidIngredientData.fluid(new FluidStack(Fluids.WATER, fluid.getAmount())));
                    reloadCanvas();
                    reloadProperties();
                }));
    }

    @Override
    public void buildExtraItemProperties(UIElement content) {
        content.addChild(PropertiesView.createBlockConfigurator(key("input_block"),
                () -> BuiltInRegistries.BLOCK.get(getData().getInputBlock()),
                block -> getData().setInputBlock(BuiltInRegistries.BLOCK.getKey(block))));
    }

    @Override
    public void buildResultProperties(UIElement content) {
        if (!fixer()) {
            super.buildResultProperties(content);
            return;
        }
        content.addChild(PropertiesView.createBlockConfigurator(key("output_block"),
                () -> getData().getResult().getItem() instanceof BlockItem block ? block.getBlock() : Blocks.AIR,
                block -> getData().setResult(new ItemStack(block))));
    }

    @Override
    public void buildRecipeProperties(UIElement content) {
        if (!fixer()) return;
        double percent = getData().getChance() * 100.0 / CrystalFixerRecipe.FULL_CHANCE;
        content.addChild(field(key("chance"), RecipeEditorUi.doubleField(percent, 0.01, 100, chance -> {
            getData().setChance((int) Math.round(chance * CrystalFixerRecipe.FULL_CHANCE / 100));
            updateChance();
        }).setId("extendedae_chance")));
    }

    private void updateChance() {
        var type = entry.getType();
        if (preview != null) preview.setRecipe(type, getData().getChance());
        if (fallbackChance != null) fallbackChance.setText(Component.translatable("emi.extendedae.text.success_chance",
                String.format(Locale.ROOT, "%.2f%%", getData().getChance() * 100.0 / CrystalFixerRecipe.FULL_CHANCE)));
    }

    private boolean assembler() { return entry.isType(CRYSTAL_ASSEMBLER); }
    private boolean fixer() { return entry.isType(CRYSTAL_FIXER); }

    private static ItemSlot previewItemSlot(Supplier<ItemStack> item, SlotSelection selection) {
        var slot = new ItemSlot().slotStyle(style -> style.showItemTooltips(true));
        slot.bindDataSource(SupplierDataSource.of(item));
        slot.addEventListener(UIEvents.MOUSE_DOWN, event -> selectSlot(selection));
        return slot;
    }

    private static void place(UIElement panel, ItemSlot slot, String id, Rect2i bounds) {
        configureJeiOverlaySlotVisual(slot);
        panel.addChild(Ae2CanvasFactory.slot(slot, id, bounds.getX() - 1, bounds.getY() - 1));
    }

    private static Rect2i itemPosition(List<Rect2i> positions, int index, int x, int y) {
        return index < positions.size() ? positions.get(index) : new Rect2i(x, y, 16, 16);
    }

    private static int displayIndex(int length) {
        return (int) (Util.getMillis() / 1000 % length);
    }

    private static boolean sameItem(RecipeIngredient value, RecipeIngredient original) {
        if (original == null || value.getKind() != original.getKind()) return false;
        return switch (value.getKind()) {
            case ITEM -> ItemStack.matches(value.toStack(), original.toStack());
            case TAG -> Objects.equals(value.getTag(), original.getTag()) && value.getCount() == original.getCount();
            case ITEM_ABILITY -> Objects.equals(value.getItemAbility(), original.getItemAbility()) && value.getCount() == original.getCount();
            case NATIVE -> value.getNativeJson().equals(original.getNativeJson()) && value.getCount() == original.getCount();
        };
    }
}
