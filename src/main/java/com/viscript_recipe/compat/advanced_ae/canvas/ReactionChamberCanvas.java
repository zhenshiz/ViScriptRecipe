package com.viscript_recipe.compat.advanced_ae.canvas;

import com.lowdragmc.lowdraglib2.Platform;
import com.lowdragmc.lowdraglib2.configurator.ui.ConfiguratorGroup;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.SupplierDataSource;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.FluidSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.viscript_lib.gui.configurator.ViScriptItemStackAccessor;
import com.viscript_lib.util.item.ViScriptItemStack;
import com.viscript_recipe.ViScriptRecipe;
import com.viscript_recipe.compat.advanced_ae.data.ReactionChamberRecipeData;
import com.viscript_recipe.compat.advanced_ae.data.ReactionChamberRecipeData.ItemInput;
import com.viscript_recipe.compat.ae2.canvas.Ae2CanvasFactory;
import com.viscript_recipe.compat.jei.advanced_ae.ReactionChamberJeiCanvas;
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
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.Util;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.viscript_recipe.compat.advanced_ae.AdvancedAeRecipeEditorTypes.key;
import static com.viscript_recipe.compat.advanced_ae.data.ReactionChamberRecipeData.ITEM_SLOTS;
import static com.viscript_recipe.compat.advanced_ae.data.ReactionChamberRecipeData.TANK_CAPACITY;

/** 在反应仓的原生 JEI 面板上放置 VSR 的可编辑物品槽与流体槽。 */
public final class ReactionChamberCanvas extends FluidRecipeCanvas<ReactionChamberRecipeData> {
    private static final int WIDTH = 168;
    private static final int HEIGHT = 75;

    private final List<ItemInput> inputs = new ArrayList<>();
    private final RecipeIngredient[] displayed = new RecipeIngredient[ITEM_SLOTS];
    private ReactionChamberJeiCanvas preview;
    private Label fallbackEnergy;
    private ItemStack displayedOutput = ItemStack.EMPTY;
    private boolean loaded;

    public ReactionChamberCanvas(NavigationView navigation, RecipeEntry entry) {
        super(navigation, entry);
    }

    @Override
    public UIElement createCanvas() {
        loaded = false;
        preview = null;
        fallbackEnergy = null;
        inputs.clear();
        inputs.addAll(getData().getItemInputs());
        while (inputs.size() < ITEM_SLOTS) inputs.add(new ItemInput());

        var panel = Ae2CanvasFactory.panel("advanced_ae_reaction_chamber", WIDTH, HEIGHT);
        if (ViScriptRecipe.isModLoaded("jei")) {
            preview = new ReactionChamberJeiCanvas();
            updatePreview();
            panel.addChild(Ae2CanvasFactory.at(preview, 0, 0, WIDTH, HEIGHT));
        }
        if (preview == null || !preview.isAvailable()) {
            var texture = ResourceLocation.fromNamespaceAndPath("ae2", "textures/guis/reaction_chamber.png");
            panel.style(style -> style.backgroundTexture(SpriteTexture.of(texture).setSprite(5, 15, WIDTH, HEIGHT)));
            fallbackEnergy = Ae2CanvasFactory.label(Component.empty(), 39, 65, 90);
            panel.addChild(fallbackEnergy);
            updatePreview();
        }

        var positions = preview == null ? List.<Rect2i>of() : preview.slots(true, false);
        for (int index = 0; index < ITEM_SLOTS; index++) {
            var slot = itemInput(index);
            configureJeiOverlaySlotVisual(slot);
            var bounds = index < positions.size() ? positions.get(index) : new Rect2i(37 + index % 3 * 18, 9 + index / 3 * 18, 16, 16);
            panel.addChild(Ae2CanvasFactory.slot(slot, "advanced_ae_input_" + index, bounds.getX() - 1, bounds.getY() - 1));
        }
        var output = createOutputSlot(0, JEI_SLOT_SIZE);
        configureJeiOverlaySlotVisual(output);
        var itemBounds = position(false, false, new Rect2i(113, 28, 16, 16));
        panel.addChild(Ae2CanvasFactory.slot(output, "advanced_ae_item_output", itemBounds.getX() - 1, itemBounds.getY() - 1));

        placeTank(panel, fluidInput(), true, "advanced_ae_fluid_input", 4);
        placeTank(panel, createFluidOutputSlot(0), false, "advanced_ae_fluid_output", 146);
        setOutputVisibility();
        return Ae2CanvasFactory.centered(panel);
    }

    @Override
    public void load() {
        for (int index = 0; index < ITEM_SLOTS; index++) showItem(index);
        displayedOutput = getData().getItemOutput().toItemStack();
        setVisualOutput(0, displayedOutput);
        if (fluidInputSlots[0] != null) setVisualFluidInput(0, getData().getFluidInput());
        setVisualFluidOutput(0, getData().getFluidOutput());
        loaded = true;
    }

    @Override
    public void save() {
        if (!loaded) return;
        for (int index = 0; index < ITEM_SLOTS; index++) {
            if (visualIngredientSlots[index] == null) continue;
            var value = getVisualIngredient(index);
            if (!sameItem(value, displayed[index])) setItem(index, value, value.isEmpty() ? 1 : value.getCount());
        }
        getData().setItemInputs(new ArrayList<>(inputs.stream().filter(input -> !input.isEmpty()).toList()));
        var output = getVisualOutput(0).getItem();
        if (!ItemStack.matches(displayedOutput, output)) {
            getData().setItemOutput(new ViScriptItemStack(output));
            displayedOutput = output.copy();
        }
        if (fluidInputSlots[0] != null) getData().setFluidInput(getVisualFluidInput(0));
        getData().setFluidOutput(getVisualFluidOutput(0));
    }

    private ItemSlot itemInput(int index) {
        var row = inputs.get(index);
        if (row.getIngredient().getCustomJson().isBlank()) {
            var slot = createIngredientSlot(index, JEI_SLOT_SIZE);
            slot.addEventListener(UIEvents.MOUSE_DOWN, event -> {
                if (event.button == 1) setItem(index, RecipeIngredient.empty(), 1);
            }, true);
            return slot;
        }
        var items = row.getIngredient().compile().getItems();
        var slot = new ItemSlot().slotStyle(style -> style.showItemTooltips(true));
        slot.bindDataSource(SupplierDataSource.of(() -> items.length == 0 ? ItemStack.EMPTY
                : items[(int) (Util.getMillis() / 1000 % items.length)].copyWithCount(row.getAmount())));
        slot.addEventListener(UIEvents.MOUSE_DOWN, event -> selectSlot(SlotSelection.ingredient(index)));
        return slot;
    }

    private void showItem(int index) {
        if (visualIngredientSlots[index] == null) return;
        var row = inputs.get(index);
        loadIngredientSlot(index, row.getIngredient().getValue().copy().setCount(row.getAmount()));
        displayed[index] = getVisualIngredient(index);
    }

    private void setItem(int index, RecipeIngredient value, int count) {
        inputs.get(index).setIngredient(new NativeIngredientData().setValue(value.copy().setCount(1))).setAmount(count);
        showItem(index);
    }

    private FluidSlot fluidInput() {
        if (getData().getNativeFluid().isBlank()) {
            var slot = createFluidInputSlot(0);
            slot.registerValueListener(fluid -> setVisualFluidInput(0, FluidIngredientData.fluid(fluid)));
            return slot;
        }
        var fluids = getData().decodeNativeFluid(Platform.getFrozenRegistry()).getStacks();
        var slot = new FluidSlot().setAllowClickFilled(false).setAllowClickDrained(false).slotStyle(s -> s.showFluidTooltips(true));
        slot.bindDataSource(SupplierDataSource.of(() -> fluids.length == 0 ? FluidStack.EMPTY
                : fluids[(int) (Util.getMillis() / 1000 % fluids.length)].copyWithAmount(getData().getNativeFluidAmount())));
        slot.addEventListener(UIEvents.MOUSE_DOWN, event -> selectSlot(SlotSelection.fluid(0)));
        return slot;
    }

    private void placeTank(UIElement panel, FluidSlot slot, boolean input, String id, int fallbackX) {
        var bounds = position(input, true, new Rect2i(fallbackX, 6, 16, 58));
        configureJeiOverlayFluidSlotVisual(slot);
        slot.setCapacity(TANK_CAPACITY);
        slot.setId(id).addEventListener(UIEvents.MOUSE_DOWN, event -> event.stopPropagation());
        panel.addChild(slot.layout(layout -> {
            layout.positionType(TaffyPosition.ABSOLUTE);
            layout.left(bounds.getX());
            layout.top(bounds.getY());
            layout.width(16);
            layout.height(58);
        }));
    }

    private Rect2i position(boolean input, boolean fluid, Rect2i fallback) {
        if (preview == null) return fallback;
        return preview.slots(input, fluid).stream().findFirst().orElse(fallback);
    }

    @Override
    public void buildIngredientProperties(UIElement content) {
        save();
        int index = selectedSlotIndex();
        var row = inputs.get(index);
        var ingredient = row.getIngredient();
        if (ingredient.getCustomJson().isBlank()) {
            var value = ingredient.getValue();
            var kind = value.getKind() == IngredientValueKind.TAG ? IngredientValueKind.TAG : IngredientValueKind.ITEM;
            content.addChild(selector("viscript_recipe.config.ingredient.value.kind", List.of(IngredientValueKind.ITEM, IngredientValueKind.TAG),
                    kind, IngredientValueKind::displayName, selected -> {
                        setItem(index, value.copy().setKind(selected), row.getAmount());
                        reloadProperties();
                    }));
            content.addChild(kind == IngredientValueKind.TAG
                    ? PropertiesView.createItemTagConfigurator(value.getTag(), tag -> setItem(index, RecipeIngredient.tag(tag.location()), row.getAmount()))
                    : PropertiesView.removeCountConfig(PropertiesView.createItemStackConfigurator("viscript_recipe.editor.ingredient.item_slot",
                            () -> row.getIngredient().getValue().getItem(), item -> setItem(index, RecipeIngredient.item(item), row.getAmount()))));
        } else {
            addPreservedIngredientControls(content, () -> setItem(index, RecipeIngredient.item(Items.IRON_INGOT), row.getAmount()));
        }
        content.addChild(field(key("item_count"), RecipeEditorUi.intField(row.getAmount(), 1, Integer.MAX_VALUE, amount -> {
            row.setAmount(amount);
            showItem(index);
        }).setId("advanced_ae_item_count")));
    }

    @Override
    public void buildFluidProperties(UIElement content) {
        if (selectedSlotIndex() != 0 || getData().getNativeFluid().isBlank()) {
            super.buildFluidProperties(content);
            return;
        }
        addPreservedIngredientControls(content, () -> getData().setNativeFluid("").setFluidInput(
                FluidIngredientData.fluid(new FluidStack(Fluids.WATER, getData().getNativeFluidAmount()))));
        content.addChild(intField("viscript_recipe.config.create.fluid_ingredient.amount", getData().getNativeFluidAmount(),
                1, Integer.MAX_VALUE, getData()::setNativeFluidAmount));
    }

    private void addPreservedIngredientControls(UIElement content, Runnable replace) {
        content.addChildren(RecipeEditorUi.label(Component.translatable(key("preserved_ingredient"))),
                RecipeEditorUi.textButton(Component.translatable(key("replace_ingredient")), null, event -> {
                    replace.run();
                    reloadCanvas();
                    reloadProperties();
                }));
    }

    @Override
    public void buildResultProperties(UIElement content) {
        var configurator = new ViScriptItemStackAccessor().create("viscript_recipe.config.recipe.result",
                () -> new ViScriptItemStack(getSelectedOutput().getItem()),
                value -> setSelectedOutput(value.toItemStack()), true, null, null);
        if (configurator instanceof ConfiguratorGroup group) group.setCollapse(false);
        content.addChild(configurator.layout(layout -> layout.widthPercent(100)));
    }

    @Override
    public void buildRecipeProperties(UIElement content) {
        content.addChildren(field(key("energy"), RecipeEditorUi.intField(getData().getEnergy(), 0, Integer.MAX_VALUE, energy -> {
            getData().setEnergy(energy);
            updatePreview();
        }).setId("advanced_ae_energy")),
                switchField(key("fluid_output"), getData().isFluidResult(), fluid -> {
                    getData().setFluidResult(fluid);
                    setOutputVisibility();
                    updatePreview();
                }).setId("advanced_ae_output_mode"));
    }

    private void setOutputVisibility() {
        boolean fluid = getData().isFluidResult();
        visualOutputSlots[0].setDisplay(!fluid);
        fluidOutputSlots[0].setDisplay(fluid);
    }

    private void updatePreview() {
        if (preview != null) preview.setRecipe(getData().getEnergy(), getData().isFluidResult());
        if (fallbackEnergy != null) fallbackEnergy.setText(Component.translatable("emi.text.advanced_ae.ReactionChamberEnergy", getData().getEnergy() / 1000));
    }

    private static boolean sameItem(RecipeIngredient value, RecipeIngredient prior) {
        if (prior == null || value.getKind() != prior.getKind()) return false;
        return switch (value.getKind()) {
            case ITEM -> ItemStack.matches(value.toStack(), prior.toStack());
            case TAG -> Objects.equals(value.getTag(), prior.getTag()) && value.getCount() == prior.getCount();
            case ITEM_ABILITY -> Objects.equals(value.getItemAbility(), prior.getItemAbility()) && value.getCount() == prior.getCount();
            case NATIVE -> value.getNativeJson().equals(prior.getNativeJson()) && value.getCount() == prior.getCount();
        };
    }
}
