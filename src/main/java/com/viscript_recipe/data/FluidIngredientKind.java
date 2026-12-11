package com.viscript_recipe.data;

public enum FluidIngredientKind implements ITranslated {
    FLUID,
    TAG,
    NATIVE;

    @Override
    public String translatePrefix() {return "viscript_recipe.editor.fluid_ingredient.kind.";}
}
