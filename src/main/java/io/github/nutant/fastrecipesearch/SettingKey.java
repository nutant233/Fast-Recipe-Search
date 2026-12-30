package io.github.nutant.fastrecipesearch;

import io.github.nutant.fastrecipesearch.config.BootstrapConfig.ConfigValue;

public enum SettingKey {

    ENABLE("enable", "enabled", true, "Master switch for all recipe search optimizations.");

    public final ConfigValue<Boolean> spec;
    public final String translationKey;

    SettingKey(String path, String translationKey, boolean defaultValue, String comment) {
        this.spec = ConfigValue.bool(path, defaultValue, comment);
        this.translationKey = translationKey;
    }
}
