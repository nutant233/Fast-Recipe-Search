package io.github.nutant.fastrecipesearch.mixin.create;

import io.github.nutant.fastrecipesearch.compat.create.CreateDB;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Mixin(SequencedAssemblyRecipe.class)
public abstract class AssemblyMixin {

    // Only the vanilla invocation needs an SRG mapping. Both Create methods take the same arguments.
    @Redirect(method = {
            "getRecipe(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/crafting/RecipeType;Ljava/lang/Class;)Ljava/util/Optional;",
            "getRecipes(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/crafting/RecipeType;Ljava/lang/Class;)Ljava/util/stream/Stream;"
    },
              remap = false,
              at = @At(value = "INVOKE",
                       remap = true,
                       target = "Lnet/minecraft/world/item/crafting/RecipeManager;getAllRecipesFor(Lnet/minecraft/world/item/crafting/RecipeType;)Ljava/util/List;"))
    private static List<? extends Recipe<?>> fastrecipesearch$assembly(RecipeManager manager, RecipeType<SequencedAssemblyRecipe> assemblyType,
                                                                       Level world, ItemStack input, RecipeType<?> stepType, Class<?> stepClass) {
        return CreateDB.assembly(manager, assemblyType, input);
    }
}
