package io.github.nutant.fastrecipesearch.mixin;

import io.github.nutant.fastrecipesearch.IRecipeHolder;

import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import com.gto.recipesearch.IngredientTable;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(RecipeHolder.class)
public class RecipeEntryMixin<T extends Recipe<?>> implements IRecipeHolder<T> {

    @Unique
    private IngredientTable fastRecipeSearch$container;

    @Override
    public IngredientTable getIngredientTable() {
        return fastRecipeSearch$container;
    }

    @Override
    public void setIngredientTable(IngredientTable table) {
        fastRecipeSearch$container = table;
    }
}
