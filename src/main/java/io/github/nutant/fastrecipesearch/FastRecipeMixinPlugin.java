package io.github.nutant.fastrecipesearch;

import io.github.nutant.fastrecipesearch.config.BootstrapConfig.BootstrapMixinPlugin;

import java.util.Map;

/** Per-mod adapter: only declares integration-specific Mixin gates. */
public final class FastRecipeMixinPlugin extends BootstrapMixinPlugin {

    public FastRecipeMixinPlugin() {
        super(FeatureFlags.CONFIG, SettingKey.ENABLE.spec.path(), Map.of(
                "io.github.nutant.fastrecipesearch.mixin.sync.IngredientMixin", SettingKey.INGREDIENT_SYNC.spec.path()));
    }
}
