package com.viscript_recipe.gui.canvas;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextArea;
import com.viscript_recipe.data.NativeRecipeData;
import com.viscript_recipe.data.RecipeEntry;
import com.viscript_recipe.gui.editor.RecipeEditorUi;
import com.viscript_recipe.gui.views.NavigationView;

/** 用原配方的 JSON 编辑导入时保留的全部字段。 */
public final class NativeRecipeCanvas extends RecipeCanvas<NativeRecipeData> {
    private final TextArea definition = new TextArea();

    public NativeRecipeCanvas(NavigationView navigation, RecipeEntry entry) {super(navigation, entry);}

    @Override
    public UIElement createCanvas() {
        definition.setId("native_recipe_definition").layout(layout -> layout.widthPercent(100).height(160));
        return RecipeEditorUi.column().addChildren(sectionTitle("viscript_recipe.editor.native_recipe"), definition);
    }

    @Override
    public void load() {definition.setLines(getData().getDefinition().split("\\R", -1), false);}

    @Override
    public void save() {getData().setDefinition(String.join("\n", definition.getValue()));}
}
