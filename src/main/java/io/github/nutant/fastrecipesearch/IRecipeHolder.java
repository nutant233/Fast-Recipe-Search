package io.github.nutant.fastrecipesearch;

import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import com.gto.recipesearch.IngredientTable;

public interface IRecipeHolder<T extends Recipe<?>> {

    default RecipeHolder<T> self() {
        return (RecipeHolder) (Object) this;
    }

    IngredientTable getIngredientTable();

    void setIngredientTable(IngredientTable table);
}
