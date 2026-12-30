package io.github.nutant.fastrecipesearch;

import java.util.List;

/** Initial TOML values only. Both lists are editable after the config is generated. */
final class DefaultRecipeWhitelist {

    static final List<String> TYPES = List.of(
            "minecraft:crafting", "minecraft:smelting", "minecraft:blasting", "minecraft:smoking",
            "minecraft:campfire_cooking", "minecraft:stonecutting", "minecraft:smithing",
            "create:milling", "create:crushing", "create:pressing", "create:cutting",
            "create:haunting", "create:splashing", "create:filling", "create:emptying");

    private static final String CREATE = "com.simibubi.create.content.";
    static final List<String> CLASSES = List.of(
            CREATE + "kinetics.millstone.MillingRecipe",
            CREATE + "kinetics.crusher.CrushingRecipe",
            CREATE + "kinetics.press.PressingRecipe",
            CREATE + "kinetics.saw.CuttingRecipe",
            CREATE + "kinetics.fan.processing.HauntingRecipe",
            CREATE + "kinetics.fan.processing.SplashingRecipe",
            CREATE + "fluids.transfer.FillingRecipe",
            CREATE + "fluids.transfer.EmptyingRecipe");

    private DefaultRecipeWhitelist() {}
}
