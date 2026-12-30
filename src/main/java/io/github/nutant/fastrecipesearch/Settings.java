package io.github.nutant.fastrecipesearch;

import io.github.nutant.fastrecipesearch.config.BootstrapConfig.FilterValue;

import lombok.With;

import java.util.EnumMap;

/** Each config screen owns its editable switches. Filter changes replace the corresponding value. */
public record Settings(EnumMap<SettingKey, Boolean> booleans, @With FilterValue types, @With FilterValue classes) {}
