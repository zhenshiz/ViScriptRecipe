package com.viscript_recipe.gui.views;

import com.lowdragmc.lowdraglib2.editor.ui.View;
import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.texture.Icons;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.SearchComponent;
import com.lowdragmc.lowdraglib2.utils.search.IResultHandler;
import com.viscript_lib.gui.components.DraggableUI;
import com.viscript_recipe.data.*;
import com.viscript_recipe.gui.canvas.RecipeCanvas;
import com.viscript_recipe.gui.editor.RecipeEditorUi;
import com.viscript_recipe.gui.editor.RecipeProject;
import com.viscript_recipe.gui.editor.SlotSelection;
import com.viscript_recipe.network.RecipeSourcePackets;
import com.viscript_recipe.recipe.importer.RecipeImportResult;
import com.viscript_recipe.recipe.importer.RecipeImporter;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.FlexWrap;
import lombok.Getter;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class NavigationView extends View {
    private static final int MAX_RECIPE_ID_CANDIDATES = 100;

    @Getter
    private final RecipeProject project;
    @Getter @Nullable
    private RecipeEntry selectedEntry;
    @Getter
    private ResourceLocation selectedCategoryId = RecipeEditorTypes.CRAFTING_TABLE;
    @Getter
    private SlotSelection slotSelection = SlotSelection.RECIPE;
    private final UIElement entryList = RecipeEditorUi.column();
    private final UIElement addRow = createAddRow();
    private final UIElement importPanel = createImportPanel();
    private final UIElement showAllEntriesButton = createShowAllEntriesButton();
    private WorkstationSearchComponent workstationSearch;
    private List<WorkstationSearchEntry> workstationSearchEntries = List.of();
    private RecipeIdSearchComponent importRecipeSearch;
    private Label importStatusLabel;
    private boolean importOpen;
    @Getter
    private boolean aiPreviewing;

    /**
     * 切换只读浏览，保留配方选择和工作站筛选。
     *
     * @param previewing 是否正在预览 AI 修改
     */
    public void setAiPreviewing(boolean previewing) {
        aiPreviewing = previewing;
        addRow.setActive(!previewing);
        importPanel.setActive(!previewing);
        refresh();
    }
    private String importRecipeId = "";
    private String pendingImport;
    private String catalogRequest;
    private final ArrayList<ImportCandidate> incomingCatalog = new ArrayList<>();
    private volatile List<ImportCandidate> importCatalog = List.of();
    private static boolean showAllEntries = false;

    public static final String SLOT_SELECTION_CHANGED = "slot_selection_changed";
    public static final String LOAD_CANVAS = "load_canvas";
    public static final String SAVE_CANVAS = "save_canvas";
    public static final String UPDATE_STATUS = "update_status";
    private final HashMap<String, Runnable> listeners = new HashMap<>();

    public NavigationView(RecipeProject project) {
        super("viscript_recipe.view.recipe_navigation", Icons.FILE);
        this.project = project;
        addChild(createRoot());
        refresh();
    }

    public void addListener(String id, Runnable listener) {listeners.put(id, listener);}

    public void setSlotSelection(SlotSelection selection) {
        slotSelection = selection;
        refreshPropertiesView();
    }
    public void selectRecipe() {setSlotSelection(SlotSelection.RECIPE);}
    public void refreshPropertiesView() {listeners.get(SLOT_SELECTION_CHANGED).run();}
    public void loadCanvas() {
        listeners.get(LOAD_CANVAS).run();
        refresh();
    }
    public void saveCanvas() {listeners.get(SAVE_CANVAS).run();}
    public void reloadCanvas() {saveCanvas(); loadCanvas();}
    public void updateStatus() {listeners.get(UPDATE_STATUS).run();}

    /** 刷新筛选结果，当前条目不可见时选择首个匹配条目。 */
    public void refreshEntryFilter() {
        if (selectedEntry != null && !shouldShow(selectedEntry)) {
            selectEntry(getRecipeFile().getEntries().stream().filter(this::shouldShow).findFirst().orElse(null));
        } else refresh();
    }

    private UIElement createRoot() {
        var root = RecipeEditorUi.panelRoot();
        root.addChildren(
                RecipeEditorUi.sectionTitle("viscript_recipe.editor.entries"),
                RecipeEditorUi.fieldGroup("viscript_recipe.editor.workstation", createWorkstationSearch()),
                addRow,
                importPanel,
                showAllEntriesButton,
                createEntryScroller()
        );
        return root;
    }

    private WorkstationSearchComponent createWorkstationSearch() {
        workstationSearchEntries = createWorkstationSearchEntries();
        workstationSearch = new WorkstationSearchComponent(new SearchComponent.ISearchUI<>() {
            @Override
            public @NotNull String resultText(@NotNull RecipeEditorCategory category) {
                return category.displayName().getString();
            }

            @Override
            public void onResultSelected(RecipeEditorCategory value) {
            }

            @Override
            public void search(String word, IResultHandler<RecipeEditorCategory> searchHandler) {
                var normalized = normalizeSearch(word);
                for (var entry : workstationSearchEntries) {
                    if (entry.matches(normalized)) {
                        searchHandler.acceptResult(entry.category());
                    }
                }
            }
        });
        workstationSearch.setCandidateUIProvider(this::createWorkstationCandidate)
                .setSelected(getSelectedCategory(), false)
                .setOnValueChanged(this::setSelectedCategoryId)
                .searchStyle(style -> {
                    style.maxItemCount(8);
                    style.scrollerViewHeight(126);
                });
        workstationSearch.preview.setOverflowVisible(false);
        workstationSearch.textField.setOverflowVisible(false);
        workstationSearch.layout(layout -> {
            layout.widthPercent(100);
            layout.height(20);
        });
        return workstationSearch;
    }

    public RecipeFile getRecipeFile() {return project.getRecipeFile();}

    public RecipeEditorCategory getSelectedCategory() {
        return RecipeEditorTypes.requireCategory(selectedCategoryId);
    }

    public void addEntry() {
        var type = RecipeEditorTypes.defaultTypeForCategory(selectedCategoryId);
        var entry = new RecipeEntry().setType(type).setRecipeId(nextGeneratedRecipeId());
        entry.applyDefaultData();
        getRecipeFile().getEntries().add(entry);
        selectEntry(entry);
    }

    public void duplicateEntry(RecipeEntry entry) {
        if (entry == null) return;
        var entries = getRecipeFile().getEntries();
        var sourceIndex = entries.indexOf(entry);
        if (sourceIndex < 0) {
            return;
        }
        var duplicate = entry.copy().setRecipeId(nextDuplicateRecipeId(entry.getRecipeId()));
        entries.add(sourceIndex + 1, duplicate);
        selectEntry(duplicate);
    }

    public RecipeImportResult importRecipe(ResourceLocation recipeId) {
        if (recipeId == null) {
            return RecipeImportResult.failure("viscript_recipe.editor.import_recipe.error.invalid_id");
        }
        if (recipeIdExists(recipeId)) {
            return RecipeImportResult.failure("viscript_recipe.editor.import_recipe.error.duplicate_id");
        }
        return insertImported(RecipeImporter.importRecipe(recipeId));
    }

    private RecipeImportResult insertImported(RecipeImportResult result) {
        if (!result.successful()) return result;
        var importedIds = new HashSet<ResourceLocation>();
        for (var entry : result.entries()) {
            if (recipeIdExists(entry.getRecipeId()) || !importedIds.add(entry.getRecipeId())) {
                return RecipeImportResult.failure("viscript_recipe.editor.import_recipe.error.duplicate_id");
            }
        }
        var entries = getRecipeFile().getEntries();
        var insertIndex = selectedEntry == null ? entries.size() : entries.indexOf(selectedEntry) + 1;
        if (insertIndex <= 0 || insertIndex > entries.size()) {
            insertIndex = entries.size();
        }
        entries.addAll(insertIndex, result.entries());
        selectEntry(result.entry());
        return result;
    }

    public void removeEntry(RecipeEntry entry) {
        var entries = getRecipeFile().getEntries();
        var removedIndex = entries.indexOf(entry);
        entries.remove(entry);
        selectEntry(findNearestEntryInCategory(removedIndex, selectedCategoryId));
    }

    public void selectEntry(RecipeEntry entry) {
        if (entry != null) {
            var category = RecipeEditorTypes.require(entry.getType()).category();
            if (!category.equals(selectedCategoryId)) selectedCategoryId = category;
        }
        saveCanvas();
        selectedEntry = entry;
        loadCanvas();
        selectRecipe();
        refresh();
    }

    public RecipeEditorType getSelectedRecipeType() {
        return selectedEntry == null ? null : RecipeEditorTypes.require(selectedEntry.getType());
    }

    public void setSelectedRecipeType(RecipeEditorType type) {
        if (selectedEntry == null || !type.category().equals(selectedCategoryId)) {
            return;
        }
        saveCanvas();
        selectedEntry.setType(type.id()).applyDefaultData();
        loadCanvas();
        selectRecipe();
    }

    public void reorderSelectedCategoryEntries(List<RecipeEntry> orderedEntries) {
        if (orderedEntries == null || orderedEntries.isEmpty()) return;
        var entries = getRecipeFile().getEntries();
        var visibleEntries = entries.stream().filter(this::shouldShow).toList();
        if (visibleEntries.size() != orderedEntries.size() || !containsSameEntries(visibleEntries, orderedEntries)) {
            return;
        }
        if (sameEntryOrder(visibleEntries, orderedEntries)) return;
        var nextIndex = 0;
        for (int i = 0; i < entries.size(); i++) {
            if (shouldShow(entries.get(i))) entries.set(i, orderedEntries.get(nextIndex++));
        }
    }

    @Nullable
    private RecipeEntry findNearestEntryInCategory(int preferredIndex, ResourceLocation category) {
        var entries = getRecipeFile().getEntries();
        if (entries.isEmpty()) {
            return null;
        }
        for (int i = Math.min(preferredIndex, entries.size() - 1); i >= 0; i--) {
            var entry = entries.get(i);
            if (project.isShowDisabledRecipesOnly() ? !entry.isEnabled() : isEntryInCategory(entry, category)) {
                return entry;
            }
        }
        for (int i = Math.max(0, preferredIndex); i < entries.size(); i++) {
            var entry = entries.get(i);
            if (project.isShowDisabledRecipesOnly() ? !entry.isEnabled() : isEntryInCategory(entry, category)) {
                return entry;
            }
        }
        return null;
    }

    private ResourceLocation nextDuplicateRecipeId(@Nullable ResourceLocation sourceId) {
        var sourcePath = sourceId == null ? "recipe" : sourceId.getPath();
        var namespace = getRecipeFile().getRecipeNamespace();
        var copyPath = sourcePath + "_copy";
        var candidate = ResourceLocation.fromNamespaceAndPath(namespace, copyPath);
        if (!recipeIdExists(candidate)) {
            return candidate;
        }
        var index = 2;
        while (true) {
            candidate = ResourceLocation.fromNamespaceAndPath(namespace, copyPath + "_" + index);
            if (!recipeIdExists(candidate)) {
                return candidate;
            }
            index++;
        }
    }

    private ResourceLocation nextGeneratedRecipeId() {
        var namespace = getRecipeFile().getRecipeNamespace();
        var index = getRecipeFile().getEntries().size() + 1;
        while (true) {
            var candidate = ResourceLocation.fromNamespaceAndPath(namespace, "recipe_" + index);
            if (!recipeIdExists(candidate)) {
                return candidate;
            }
            index++;
        }
    }

    private boolean recipeIdExists(ResourceLocation recipeId) {
        for (var entry : getRecipeFile().getEntries()) {
            if (recipeId.equals(entry.getRecipeId())) {
                return true;
            }
        }
        return false;
    }

    private boolean containsSameEntries(List<RecipeEntry> currentEntries, List<RecipeEntry> orderedEntries) {
        var remaining = Collections.newSetFromMap(new IdentityHashMap<RecipeEntry, Boolean>());
        remaining.addAll(currentEntries);
        for (var entry : orderedEntries) {
            if (!remaining.remove(entry)) {
                return false;
            }
        }
        return remaining.isEmpty();
    }

    private boolean sameEntryOrder(List<RecipeEntry> currentEntries, List<RecipeEntry> orderedEntries) {
        for (int i = 0; i < currentEntries.size(); i++) {
            if (currentEntries.get(i) != orderedEntries.get(i)) {
                return false;
            }
        }
        return true;
    }

    public void setSelectedCategoryId(RecipeEditorCategory category) {
        if (category == null || selectedCategoryId.equals(category.id())) {
            return;
        }
        selectedCategoryId = category.id();
        saveCanvas();
        selectedEntry = findFirstEntryInCategory(selectedCategoryId);
        loadCanvas();
        selectRecipe();
    }

    @Nullable
    private RecipeEntry findFirstEntryInCategory(ResourceLocation category) {
        for (var entry : getRecipeFile().getEntries()) {
            if (isEntryInCategory(entry, category) && (!project.isShowDisabledRecipesOnly() || !entry.isEnabled())) {
                return entry;
            }
        }
        return null;
    }

    static boolean isEntryInCategory(RecipeEntry entry, ResourceLocation category) {
        return RecipeEditorTypes.isInCategory(entry.getType(), category);
    }

    private List<WorkstationSearchEntry> createWorkstationSearchEntries() {
        return RecipeEditorTypes.availableCategories().stream()
                .map(WorkstationSearchEntry::new).toList();
    }

    private static String normalizeSearch(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).trim();
    }

    private UIElement createWorkstationCandidate(RecipeEditorCategory category) {
        if (category == null) {
            return RecipeEditorUi.label(Component.literal("---")).layout(layout -> {
                layout.widthPercent(100);
                layout.height(14);
            });
        }
        var name = RecipeEditorUi.label(category.displayName())
                .textStyle(style -> style
                        .textWrap(TextWrap.HOVER_ROLL)
                        .adaptiveWidth(false));
        name.setOverflowVisible(false);
        var owner = RecipeEditorUi.label(category.ownerName())
                .textStyle(style -> style
                        .textAlignHorizontal(Horizontal.RIGHT)
                        .textColor(ColorPattern.LIGHT_GRAY.color)
                        .textWrap(TextWrap.HOVER_ROLL)
                        .adaptiveWidth(false));
        owner.setOverflowVisible(false);
        return RecipeEditorUi.row().layout(layout -> {
            layout.widthPercent(100);
            layout.height(14);
            layout.alignItems(AlignItems.CENTER);
        }).addChildren(
                createWorkstationCell(name),
                createWorkstationCell(owner)
        ).setOverflowVisible(false);
    }

    private UIElement createWorkstationCell(UIElement label) {
        label.layout(layout -> {
            layout.widthPercent(100);
            layout.heightPercent(100);
        });
        label.setOverflowVisible(false);
        return new UIElement().layout(layout -> {
            layout.widthPercent(50);
            layout.heightPercent(100);
        }).addChild(label).setOverflowVisible(false);
    }

    private UIElement createAddRow() {
        return RecipeEditorUi.row().layout(layout -> {
            layout.widthPercent(100);
            layout.height(20);
            layout.gapAll(3);
        }).addChildren(
                RecipeEditorUi.iconButton(Icons.ADD, "viscript_recipe.editor.add_recipe", event -> addEntry())
                        .layout(layout -> layout.flex(1).height(20)),
                RecipeEditorUi.iconButton(Icons.IMPORT, "viscript_recipe.editor.import_recipe",
                                event -> setImportPanelOpen(!importOpen))
                        .layout(layout -> layout.flex(1).height(20))
        );
    }

    private UIElement createImportPanel() {
        importRecipeSearch = createImportRecipeSearch();

        var controls = RecipeEditorUi.row().layout(layout -> {
            layout.widthPercent(100);
            layout.height(20);
            layout.gapAll(2);
            layout.alignItems(AlignItems.CENTER);
        }).addChildren(
                importRecipeSearch,
                RecipeEditorUi.iconButton(Icons.CHECK, "viscript_recipe.editor.import_recipe.confirm", event -> submitImport())
                        .layout(layout -> layout.width(20).height(20)),
                RecipeEditorUi.iconButton(Icons.CLOSE, "viscript_recipe.editor.import_recipe.cancel",
                                event -> setImportPanelOpen(false))
                        .layout(layout -> layout.width(20).height(20))
        );

        importStatusLabel = RecipeEditorUi.label(Component.translatable("viscript_recipe.editor.import_recipe.hint"));
        importStatusLabel.textStyle(style -> style
                .textColor(ColorPattern.LIGHT_GRAY.color)
                .textWrap(TextWrap.HOVER_ROLL)
                .adaptiveWidth(false));
        importStatusLabel.layout(layout -> {
            layout.widthPercent(100);
            layout.height(14);
        });
        importStatusLabel.setOverflowVisible(false);

        var panel = RecipeEditorUi.column().layout(layout -> {
            layout.widthPercent(100);
            layout.gapAll(3);
            layout.paddingAll(3);
        }).style(style -> style.backgroundTexture(ColorPattern.T_DARK_GRAY.rectTexture())).addChildren(
                RecipeEditorUi.fieldGroup("viscript_recipe.editor.import_recipe_id", controls),
                importStatusLabel
        );
        panel.setDisplay(false);
        return panel;
    }

    private RecipeIdSearchComponent createImportRecipeSearch() {
        var search = new RecipeIdSearchComponent(new SearchComponent.ISearchUI<>() {
            @Override
            public @NotNull String resultText(@NotNull ResourceLocation value) {return value.toString();}

            @Override
            public void onResultSelected(ResourceLocation value) {
                importRecipeId = value == null ? "" : value.toString();
            }

            @Override
            public void search(String word, IResultHandler<ResourceLocation> searchHandler) {
                var tokens = normalizeSearch(word).split("\\s+");
                int accepted = 0;
                for (var candidate : importCatalog) {
                    if (candidate.matches(tokens)) {
                        searchHandler.acceptResult(candidate.id());
                        if (++accepted >= MAX_RECIPE_ID_CANDIDATES) return;
                    }
                }
            }
        });
        search.setCandidateUIProvider(this::createRecipeIdCandidate)
                .setOnValueChanged(value -> importRecipeId = value == null ? "" : value.toString())
                .searchStyle(style -> {
                    style.maxItemCount(8);
                    style.scrollerViewHeight(128);
                    style.closeAfterSelect(true);
                });
        search.preview.setOverflowVisible(false);
        search.textField.setOverflowVisible(false);
        search.textField.setResourceLocationOnly();
        search.textField.textFieldStyle(style -> style.placeholder(Component.translatable("viscript_recipe.editor.import_recipe.placeholder")));
        search.layout(layout -> {
            layout.flex(1);
            layout.height(18);
        });
        return search;
    }

    /**
     * 将同一次请求的目录按配方 ID 排序后交给搜索线程。
     *
     * @param request 当前编辑视图的目录请求
     * @param batch 以配方类型分组的标识列表
     * @param complete 是否已收到最后一批标识
     */
    public void receiveCatalog(String request, CompoundTag batch, boolean complete) {
        if (!request.equals(catalogRequest)) return;
        for (var type : batch.getAllKeys()) {
            for (var value : batch.getList(type, Tag.TAG_STRING)) {
                var id = ResourceLocation.parse(value.getAsString());
                incomingCatalog.add(new ImportCandidate(id, normalizeSearch(id + " " + type)));
            }
        }
        if (complete) {
            incomingCatalog.sort(Comparator.comparing(candidate -> candidate.id().toString()));
            importCatalog = List.copyOf(incomingCatalog);
            incomingCatalog.clear();
            catalogRequest = null;
            if (importRecipeSearch.isOpen()) importRecipeSearch.onSearchWordChanged(importRecipeSearch.textField.getRawText());
        }
    }

    private record ImportCandidate(ResourceLocation id, String searchText) {
        boolean matches(String[] words) {
            for (var word : words) if (!searchText.contains(word)) return false;
            return true;
        }
    }

    private UIElement createRecipeIdCandidate(ResourceLocation recipeId) {
        if (recipeId == null) {
            return RecipeEditorUi.label(Component.literal("---")).layout(layout -> {
                layout.widthPercent(100);
                layout.height(14);
            });
        }
        var id = RecipeEditorUi.label(Component.literal(recipeId.toString()))
                .textStyle(style -> style
                        .textWrap(TextWrap.HOVER_ROLL)
                        .adaptiveWidth(false));
        id.setOverflowVisible(false);
        return id.layout(layout -> {
            layout.widthPercent(100);
            layout.height(14);
            layout.alignItems(AlignItems.CENTER);
        }).setOverflowVisible(false);
    }

    private void setImportPanelOpen(boolean open) {
        // 搜索候选浮层挂在编辑器根节点，收起面板时要单独关闭。
        if (!open && importRecipeSearch.isOpen()) {
            importRecipeSearch.hide();
        }
        importOpen = open;
        pendingImport = null;
        incomingCatalog.clear();
        importCatalog = List.of();
        catalogRequest = open ? UUID.randomUUID().toString() : null;
        if (open) RecipeSourcePackets.requestCatalog(catalogRequest);
        importPanel.setDisplay(open);
        if (open && (importRecipeId == null || importRecipeId.isBlank())) {
            setImportStatus(Component.translatable("viscript_recipe.editor.import_recipe.hint"), ColorPattern.LIGHT_GRAY.color);
        }
    }

    private void submitImport() {
        var rawText = importRecipeSearch == null ? "" : importRecipeSearch.textField.getRawText();
        var recipeIdText = rawText.isBlank() ? importRecipeId : rawText.trim();
        var recipeId = ResourceLocation.tryParse(recipeIdText);
        if (recipeId == null) {
            setImportStatus(Component.translatable("viscript_recipe.editor.import_recipe.error.invalid_id"), ColorPattern.RED.color);
            return;
        }
        if (recipeIdExists(recipeId)) {
            setImportStatus(Component.translatable("viscript_recipe.editor.import_recipe.error.duplicate_id"), ColorPattern.RED.color);
            return;
        }
        pendingImport = UUID.randomUUID().toString();
        setImportStatus(Component.translatable("viscript_recipe.editor.import_recipe.loading"), ColorPattern.LIGHT_GRAY.color);
        RecipeSourcePackets.requestImport(recipeId, pendingImport);
    }

    /**
     * 将服务端导入的全部条目插入发起请求的工程。
     *
     * @param request 导入请求标识
     * @param encoded 服务端序列化的配方条目
     * @param message 导入结果说明
     */
    public void finishImport(String request, ListTag encoded, Component message) {
        if (!request.equals(pendingImport) || aiPreviewing) return;
        pendingImport = null;
        var imported = new ArrayList<RecipeEntry>();
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (int i = 0; i < encoded.size(); i++) {
            var entry = new RecipeEntry();
            entry.deserializeNBT(level.registryAccess(), encoded.getCompound(i));
            imported.add(entry);
        }
        var result = imported.isEmpty() ? RecipeImportResult.failure(message)
                : insertImported(RecipeImportResult.success(imported, message));
        setImportStatus(result.message(), result.successful() ? ColorPattern.GREEN.color : ColorPattern.RED.color);
        if (result.successful()) {
            importRecipeId = "";
            importRecipeSearch.setSelected(null, false);
            importRecipeSearch.textField.setText("", false);
        }
    }

    private void setImportStatus(Component message, int color) {
        if (importStatusLabel == null) {
            return;
        }
        importStatusLabel.setText(message);
        importStatusLabel.textStyle(style -> style
                .textColor(color)
                .textWrap(TextWrap.HOVER_ROLL)
                .adaptiveWidth(false));
    }

    private ScrollerView createEntryScroller() {
        var scroller = new ScrollerView();
        scroller.layout(layout -> {
            layout.widthPercent(100);
            layout.flex(1);
        });
        scroller.style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        scroller.viewPort.style(style -> style.backgroundTexture(IGuiTexture.EMPTY));
        scroller.viewPort.layout(layout -> layout.paddingAll(0));
        scroller.verticalScroller.headButton.setDisplay(false);
        scroller.verticalScroller.tailButton.setDisplay(false);
        scroller.horizontalScroller.setDisplay(false);
        scroller.addScrollViewChild(entryList.layout(layout -> {
            layout.widthPercent(100);
            layout.gapAll(2);
        }));
        return scroller;
    }

    private UIElement createShowAllEntriesButton() {
        return RecipeCanvas.switchField("viscript_recipe.editor.show_all_recipes",
                showAllEntries, bl -> { showAllEntries = bl; refresh(); });
    }

    private void refresh() {
        refreshWorkstationSearch();
        entryList.clearAllChildren();
        var visibleEntries = getRecipeFile().getEntries().stream().filter(this::shouldShow).toList();
        var draggableEntries = new DraggableUI<>(visibleEntries, this::reorderSelectedCategoryEntries);
        draggableEntries.layout(layout -> {
            layout.widthPercent(100);
            layout.gapAll(2);
            layout.paddingAll(0);
            layout.flexDirection(FlexDirection.COLUMN);
            layout.wrap(FlexWrap.NO_WRAP);
        });
        var visibleIndex = 0;
        for (var entry : visibleEntries) {
            var dragHandle = createDragHandle();
            dragHandle.setActive(!aiPreviewing);
            draggableEntries.addSortableCard(entry, createEntryRow(entry, visibleIndex++, dragHandle), dragHandle);
        }
        draggableEntries.addChild(createTailDropZone());
        entryList.addChild(draggableEntries);
    }

    private boolean shouldShow(RecipeEntry entry) {
        if (project.isShowDisabledRecipesOnly()) return !entry.isEnabled();
        return showAllEntries || isEntryInCategory(entry, selectedCategoryId);
    }

    private void refreshWorkstationSearch() {
        workstationSearchEntries = createWorkstationSearchEntries();
        if (workstationSearch == null || workstationSearch.isOpen()) {
            return;
        }
        var selectedCategory = getSelectedCategory();
        if (workstationSearch.getValue() != selectedCategory) {
            workstationSearch.setSelected(selectedCategory, false);
        }
    }

    private UIElement createEntryRow(RecipeEntry entry, int index, UIElement dragHandle) {
        var selected = entry == selectedEntry;
        var label = entryLabel(entry, index);
        var button = new Button()
                .setText(label)
                .setOnClick(event -> selectEntry(entry))
                .textStyle(style -> style
                        .textAlignHorizontal(Horizontal.LEFT)
                        .textWrap(TextWrap.HOVER_ROLL)
                        .adaptiveWidth(false)
                        .textColor(entryTextColor(entry)));
        button.text.layout(layout -> {
            layout.flex(1);
            layout.heightPercent(100);
        });
        button.text.setOverflowVisible(false);
        button.layout(layout -> {
            layout.widthPercent(100);
            layout.height(22);
        });
        button.setOverflowVisible(false);
        button.buttonStyle(style -> style
                .baseTexture(selected ? ColorPattern.GRAY.rectTexture() : ColorPattern.DARK_GRAY.rectTexture())
                .hoverTexture(ColorPattern.GRAY.rectTexture())
                .pressedTexture(ColorPattern.SEAL_BLACK.rectTexture()));
        return new UIElement().addClass("recipe_entry_row").layout(layout -> {
            layout.widthPercent(100);
            layout.height(22);
            layout.gapAll(2);
            layout.flexDirection(FlexDirection.ROW);
        }).addChildren(
                dragHandle,
                button.layout(layout -> layout.flex(1)),
                RecipeEditorUi.iconButton(Icons.COPY, "viscript_recipe.editor.duplicate", event -> duplicateEntry(entry))
                        .setActive(!aiPreviewing)
                        .layout(layout -> layout.width(20).height(22)),
                RecipeEditorUi.iconButton(Icons.DELETE, "viscript_recipe.editor.delete", event -> removeEntry(entry))
                        .setActive(!aiPreviewing)
                        .layout(layout -> layout.width(20).height(22))
        );
    }

    static UIElement createDragHandle() {
        var handle = RecipeEditorUi.iconButton(Icons.GRID, "viscript_recipe.editor.drag_reorder", event -> {
        });
        handle.layout(layout -> {
            layout.width(18);
            layout.height(22);
        });
        handle.buttonStyle(style -> style
                .baseTexture(ColorPattern.DARK_GRAY.rectTexture())
                .hoverTexture(ColorPattern.GRAY.rectTexture())
                .pressedTexture(ColorPattern.SEAL_BLACK.rectTexture()));
        return handle;
    }

    static UIElement createTailDropZone() {
        return new UIElement().layout(layout -> {
            layout.widthPercent(100);
            layout.height(18);
        });
    }

    static int entryTextColor(RecipeEntry entry) {
        return entry.isEnabled() ? ColorPattern.WHITE.color : ColorPattern.LIGHT_GRAY.color;
    }

    static Component entryLabel(RecipeEntry entry, int index) {
        return Component.translatable(
                "viscript_recipe.editor.entry_label",
                index + 1,
                RecipeEditorTypes.require(entry.getType()).displayName(),
                entry.getRecipeId().toString()
        );
    }

    private record WorkstationSearchEntry(RecipeEditorCategory category, String searchText) {
        WorkstationSearchEntry(RecipeEditorCategory category) {
            this(category, workstationSearchText(category));
        }

        private boolean matches(String normalizedWord) {
            if (normalizedWord.isBlank()) return true;
            for (var token : normalizedWord.split("\\s+")) {
                if (!searchText.contains(token)) {
                    return false;
                }
            }
            return true;
        }

        static String workstationSearchText(RecipeEditorCategory category) {
            return normalizeSearch(String.join(" ",
                    category.displayName().getString(),
                    Component.translatable(category.translationKey()).getString(),
                    category.ownerModId(),
                    category.id().toString(),
                    category.workstationItemId() == null ? "" : category.workstationItemId().toString()
            ));
        }
    }

    private static class WorkstationSearchComponent extends SearchComponent<RecipeEditorCategory> {
        private WorkstationSearchComponent(ISearchUI<RecipeEditorCategory> searchUI) {
            super(searchUI);
        }

        @Override
        public void show() {
            super.show();
            textField.setText("", false);
            onSearchWordChanged("");
        }
    }

    private class RecipeIdSearchComponent extends SearchComponent<ResourceLocation> {
        private RecipeIdSearchComponent(ISearchUI<ResourceLocation> searchUI) {
            super(searchUI);
        }

        @Override
        protected void onSearchWordChanged(@NotNull String word) {
            importRecipeId = word;
            super.onSearchWordChanged(word);
        }

        @Override
        public void show() {
            super.show();
            textField.setText(importRecipeId == null ? "" : importRecipeId, false);
            onSearchWordChanged(importRecipeId == null ? "" : importRecipeId);
        }
    }
}
