package io.github.nutant.fastrecipesearch.compat;

import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.illusivesoulworks.polymorph.api.PolymorphApi;

public class Polymorph {

    @SuppressWarnings("unchecked")
    public static <T extends Recipe<C>, C extends Container> T getBlockEntityRecipe(RecipeType<T> type, C inventory, Level level, BlockEntity blockEntity) {
        var data = PolymorphApi.common().getRecipeData(blockEntity).orElse(null);
        if (data == null) return null;
        Recipe<?> selected = data.getSelectedRecipe().orElse(null);
        if (selected == null || selected.getType() != type) return null;
        T recipe = (T) selected;
        return recipe.matches(inventory, level) ? recipe : null;
    }
}
