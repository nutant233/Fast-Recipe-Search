package io.github.nutant.fastrecipesearch;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class Config {

    public static final String MODID = "fastrecipesearch";
    public static final Logger LOGGER = LogManager.getLogger(MODID);

    public enum OptimizeMode {
        ALL,
        VANILLA,
        WHITELIST,
        BLACKLIST
    }

    private static final Settings STARTUP = readForEditing();
    public static final boolean isEnable = STARTUP.booleans().get(SettingKey.ENABLE);
    public static final boolean ingredient_sync = STARTUP.booleans().get(SettingKey.INGREDIENT_SYNC);
    public static final boolean create = STARTUP.booleans().get(SettingKey.CREATE);
    public static final OptimizeMode optimizeTypeMode = OptimizeMode.valueOf(STARTUP.types().mode().name());
    public static final Set<String> optimizeTypeWhitelist = Set.copyOf(STARTUP.types().whitelist());
    public static final Set<String> optimizeTypeBlacklist = Set.copyOf(STARTUP.types().blacklist());
    public static final OptimizeMode recipeClassMode = OptimizeMode.valueOf(STARTUP.classes().mode().name());
    public static final Set<String> recipeClassWhitelist = Set.copyOf(STARTUP.classes().whitelist());
    public static final Set<String> recipeClassBlacklist = Set.copyOf(STARTUP.classes().blacklist());

    private Config() {}

    public static Settings readForEditing() {
        var config = FeatureFlags.CONFIG;
        var values = new EnumMap<SettingKey, Boolean>(SettingKey.class);
        for (var key : SettingKey.values()) values.put(key, config.bool(key.spec.path()));
        return new Settings(values, config.filter(FeatureFlags.RECIPE_TYPES.path()), config.filter(FeatureFlags.RECIPE_CLASSES.path()));
    }

    public static void save(Settings settings) {
        var values = new LinkedHashMap<String, Object>();
        settings.booleans().forEach((key, value) -> values.put(key.spec.path(), value));
        FeatureFlags.CONFIG.save(values, Map.of(
                FeatureFlags.RECIPE_TYPES.path(), settings.types(),
                FeatureFlags.RECIPE_CLASSES.path(), settings.classes()));
    }
}
