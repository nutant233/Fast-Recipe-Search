package io.github.nutant.fastrecipesearch;

import io.github.nutant.fastrecipesearch.config.BootstrapConfig;
import io.github.nutant.fastrecipesearch.config.BootstrapConfig.FilterSpec;

import net.minecraftforge.fml.loading.FMLLoader;

import com.electronwill.nightconfig.core.CommentedConfig;
import org.apache.logging.log4j.LogManager;

import java.util.Properties;

/** Fast Recipe Search declarations for the reusable early bootstrap config package. */
public final class FeatureFlags {

    public static final FilterSpec RECIPE_TYPES = FilterSpec.whitelist("optimize_type", DefaultRecipeWhitelist.TYPES,
            true, "Recipe type IDs");
    public static final FilterSpec RECIPE_CLASSES = FilterSpec.whitelist("recipe_class", DefaultRecipeWhitelist.CLASSES,
            false, "Recipe class names or package prefixes ending with a dot");

    public static final BootstrapConfig CONFIG = load();

    private static BootstrapConfig load() {
        var config = new BootstrapConfig("fast_recipe_search", FMLLoader.getGamePath().resolve("config"), LogManager.getLogger(Config.MODID));
        for (var key : SettingKey.values()) config.value(key.spec);
        return config.filter(RECIPE_TYPES).filter(RECIPE_CLASSES).legacy(FeatureFlags::migrate).load();
    }

    private static void migrate(Properties properties, CommentedConfig toml) {
        copyBoolean(properties, toml, SettingKey.ENABLE);
        copyBoolean(properties, toml, SettingKey.INGREDIENT_SYNC);
        String mode = properties.getProperty("optimize_type_mode", properties.getProperty("optimize_mode"));
        if (mode == null && properties.containsKey("optimize_only_vanilla"))
            mode = Boolean.parseBoolean(properties.getProperty("optimize_only_vanilla")) ? "vanilla" : "all";
        if (mode != null) toml.set("optimize_type.mode", mode);
        copyList(properties, toml, "optimize_type.whitelist", "optimize_type_whitelist", "optimize_whitelist", true);
        copyList(properties, toml, "optimize_type.blacklist", "optimize_type_blacklist", "optimize_blacklist", true);
        copy(properties, toml, "recipe_class_mode", "recipe_class.mode");
        copyList(properties, toml, "recipe_class.whitelist", "recipe_class_whitelist", null, false);
        copyList(properties, toml, "recipe_class.blacklist", "recipe_class_blacklist", null, false);
    }

    private static void copy(Properties source, CommentedConfig target, String from, String to) {
        if (source.containsKey(from)) target.set(to, source.getProperty(from));
    }

    private static void copyBoolean(Properties source, CommentedConfig target, SettingKey key) {
        String path = key.spec.path();
        String value = source.getProperty(path);
        if (value != null) target.set(path, Boolean.parseBoolean(value));
    }

    private static void copyList(Properties source, CommentedConfig target,
                                 String to, String primary, String fallback, boolean lowercase) {
        String value = source.getProperty(primary);
        if (value == null && fallback != null) value = source.getProperty(fallback);
        if (value != null) target.set(to, java.util.Arrays.stream(value.split(",")).map(String::trim)
                .filter(s -> !s.isEmpty()).map(s -> lowercase ? s.toLowerCase(java.util.Locale.ROOT) : s).toList());
    }

    private FeatureFlags() {}
}
