package io.github.nutant.fastrecipesearch;

import io.github.nutant.fastrecipesearch.config.BootstrapConfig.ConfigValue;

public enum SettingKey {

    ENABLE("enable", "enabled", true, "Master switch for all recipe search optimizations."),
    CREATE("compat.create", "create", true, "Create 6.x saw and sequenced assembly optimizations."),
    INGREDIENT_SYNC("ingredient_sync", "sync", false, "Optimize ingredient synchronization. May be incompatible with some mods.");

    public final ConfigValue<Boolean> spec;
    public final String translationKey;

    SettingKey(String path, String translationKey, boolean defaultValue, String comment) {
        this.spec = ConfigValue.bool(path, defaultValue, comment);
        this.translationKey = translationKey;
    }
}
