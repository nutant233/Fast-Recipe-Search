package io.github.nutant.fastrecipesearch;

import io.github.nutant.fastrecipesearch.config.BootstrapConfig.BootstrapMixinPlugin;

import java.util.Map;

/** Per-mod adapter: only declares integration-specific Mixin gates. */
public final class FastRecipeMixinPlugin extends BootstrapMixinPlugin {

    private static final String CREATE_PREFIX = "io.github.nutant.fastrecipesearch.mixin.create.";

    public FastRecipeMixinPlugin() {
        super(FeatureFlags.CONFIG, SettingKey.ENABLE.spec.path(), Map.of(
                CREATE_PREFIX, SettingKey.CREATE.spec.path(),
                "io.github.nutant.fastrecipesearch.mixin.sync.IngredientMixin", SettingKey.INGREDIENT_SYNC.spec.path()));
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        return super.shouldApplyMixin(target, mixin) && (!mixin.startsWith(CREATE_PREFIX) || modMajorVersion("create", 6));
    }
}
