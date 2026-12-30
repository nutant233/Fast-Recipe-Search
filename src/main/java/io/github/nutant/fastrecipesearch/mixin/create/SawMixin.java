package io.github.nutant.fastrecipesearch.mixin.create;

import io.github.nutant.fastrecipesearch.compat.create.CreateDB;

import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.processing.recipe.ProcessingInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.function.Predicate;

@Mixin(value = SawBlockEntity.class, remap = false)
public abstract class SawMixin {

    @Shadow
    public ProcessingInventory inventory;

    @Redirect(method = "getRecipes()Ljava/util/List;",
              remap = false,
              at = @At(value = "INVOKE",
                       remap = false,
                       target = "Lcom/simibubi/create/foundation/recipe/RecipeFinder;get(Ljava/lang/Object;Lnet/minecraft/world/level/Level;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List<RecipeHolder<? extends Recipe<?>>> fastrecipesearch$saw(Object key, Level level, Predicate<RecipeHolder<? extends Recipe<?>>> filter) {
        return CreateDB.saw(level, key, filter, inventory.getStackInSlot(0));
    }
}
