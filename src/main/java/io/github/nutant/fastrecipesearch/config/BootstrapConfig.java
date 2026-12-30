package io.github.nutant.fastrecipesearch.config;

import net.minecraftforge.fml.loading.FMLLoader;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.WritingMode;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BiConsumer;

/**
 * Register declarations and call load() once during class initialization.
 * Keep Minecraft registries and client classes out of early loading.
 */
public final class BootstrapConfig {

    private final String modId;
    private final Path file;
    private final Path legacyFile;
    private final Logger logger;
    private final LinkedHashMap<String, ConfigValue<?>> values = new LinkedHashMap<>();
    private final LinkedHashMap<String, FilterSpec> filters = new LinkedHashMap<>();
    private BiConsumer<Properties, CommentedConfig> legacyMigration;
    private final HashMap<String, Object> snapshot = new HashMap<>();
    private final HashMap<String, FilterValue> filterSnapshot = new HashMap<>();

    public BootstrapConfig(String modId, Path directory, Logger logger) {
        this.modId = modId;
        this.file = directory.resolve(modId + ".toml");
        this.legacyFile = directory.resolve(modId + ".properties");
        this.logger = logger;
    }

    public BootstrapConfig legacy(BiConsumer<Properties, CommentedConfig> migration) {
        legacyMigration = migration;
        return this;
    }

    public BootstrapConfig value(ConfigValue<?> value) {
        values.put(value.path(), value);
        return this;
    }

    public BootstrapConfig filter(FilterSpec filter) {
        filters.put(filter.path(), filter);
        return this;
    }

    public BootstrapConfig load() {
        try {
            Files.createDirectories(file.getParent());
            try (var data = open()) {
                boolean migrate = legacyMigration != null && Files.notExists(file) && Files.exists(legacyFile);
                if (migrate) migrateLegacy(data);
                else if (Files.exists(file)) data.load();
                values.forEach((path, spec) -> snapshot.put(path, read(data, spec)));
                filters.forEach((path, spec) -> filterSnapshot.put(path, readFilter(data, spec)));
                boolean changed = writeMissing(data);
                if (changed || migrate || Files.notExists(file)) data.save();
                if (migrate) {
                    try {
                        Files.delete(legacyFile);
                    } catch (IOException e) {
                        logger.warn("Could not delete migrated config {}", legacyFile, e);
                    }
                }
                return this;
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not initialize " + modId + " config", e);
        }
    }

    public boolean bool(String path) {
        return value(path, Boolean.class);
    }

    public <T> T value(String path, Class<T> type) {
        return type.cast(snapshot.get(path));
    }

    public FilterValue filter(String path) {
        return filterSnapshot.get(path);
    }

    public void save(Map<String, ?> newValues, Map<String, FilterValue> newFilters) {
        try (var data = open()) {
            if (Files.exists(file)) data.load();
            newValues.forEach(data::set);
            newFilters.forEach((path, filter) -> writeFilter(data, filters.get(path), filter));
            data.save();
        }
        snapshot.putAll(newValues);
        filterSnapshot.putAll(newFilters);
    }

    public Path path() {
        return file;
    }

    private CommentedFileConfig open() {
        return CommentedFileConfig.builder(file).preserveInsertionOrder().sync().writingMode(WritingMode.REPLACE).build();
    }

    private static Object read(CommentedConfig data, ConfigValue<?> spec) {
        Object value = data.get(spec.path());
        return value != null && spec.defaultValue().getClass().isInstance(value) ? value : spec.defaultValue();
    }

    private static FilterValue readFilter(CommentedConfig data, FilterSpec spec) {
        String prefix = spec.path();
        Object rawMode = data.get(prefix + ".mode");
        Mode mode = Mode.parse(rawMode, spec.defaultMode());
        var whitelist = stringList(data.get(prefix + ".whitelist"), spec.defaultWhitelist(), spec.lowercase());
        var blacklist = stringList(data.get(prefix + ".blacklist"), spec.defaultBlacklist(), spec.lowercase());
        if ("default".equalsIgnoreCase(Objects.toString(rawMode, ""))) {
            mode = Mode.WHITELIST;
            if (whitelist.isEmpty()) whitelist = spec.defaultWhitelist();
        }
        return new FilterValue(mode, whitelist, blacklist);
    }

    private static List<String> stringList(Object value, List<String> fallback, boolean lowercase) {
        if (value == null) return fallback;
        Collection<?> parts = value instanceof Collection<?> collection ? collection : Arrays.asList(value.toString().split(","));
        var result = new LinkedHashSet<String>(parts.size());
        for (var part : parts) {
            String text = Objects.toString(part, "").trim();
            if (!text.isEmpty()) result.add(lowercase ? text.toLowerCase(Locale.ROOT) : text);
        }
        return List.copyOf(result);
    }

    private boolean writeMissing(CommentedConfig data) {
        boolean changed = false;
        for (var spec : values.values()) {
            if (!data.contains(spec.path())) {
                data.setComment(spec.path(), " " + spec.comment());
                data.set(spec.path(), spec.defaultValue());
                changed = true;
            }
        }
        for (var spec : filters.values()) {
            String oldMode = Objects.toString(data.get(spec.path() + ".mode"), "");
            boolean migrate = oldMode.equalsIgnoreCase("default");
            changed |= put(data, spec.path() + ".mode", spec.defaultMode().name().toLowerCase(Locale.ROOT), migrate, "all | vanilla | whitelist | blacklist");
            changed |= put(data, spec.path() + ".whitelist", filterSnapshot.get(spec.path()).whitelist(), migrate, spec.itemComment());
            changed |= put(data, spec.path() + ".blacklist", spec.defaultBlacklist(), false, spec.itemComment());
        }
        return changed;
    }

    private static void writeFilter(CommentedConfig data, FilterSpec spec, FilterValue filter) {
        put(data, spec.path() + ".mode", filter.mode().name().toLowerCase(Locale.ROOT), true, "all | vanilla | whitelist | blacklist");
        put(data, spec.path() + ".whitelist", filter.whitelist(), true, spec.itemComment());
        put(data, spec.path() + ".blacklist", filter.blacklist(), true, spec.itemComment());
    }

    private static boolean put(CommentedConfig data, String key, Object value, boolean replace, String comment) {
        boolean changed = false;
        if (data.getComment(key) == null) {
            data.setComment(key, " " + comment);
            changed = true;
        }
        if (replace || !data.contains(key)) {
            data.set(key, value);
            changed = true;
        }
        return changed;
    }

    private void migrateLegacy(CommentedConfig data) throws IOException {
        Properties properties = new Properties();
        try (var input = Files.newInputStream(legacyFile)) {
            properties.load(input);
        }
        legacyMigration.accept(properties, data);
    }

    public record ConfigValue<T>(String path, T defaultValue, String comment) {

        public static ConfigValue<Boolean> bool(String path, boolean value, String comment) {
            return new ConfigValue<>(path, value, comment);
        }
    }

    public enum Mode {

        ALL,
        VANILLA,
        WHITELIST,
        BLACKLIST;

        public static Mode parse(Object value, Mode fallback) {
            if (value == null) return fallback;
            try {
                return valueOf(value.toString().trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return fallback;
            }
        }
    }

    public record FilterSpec(String path, Mode defaultMode, List<String> defaultWhitelist,
                             List<String> defaultBlacklist, boolean lowercase, String itemComment) {

        public static FilterSpec whitelist(String path, List<String> defaults, boolean lowercase, String itemComment) {
            return new FilterSpec(path, Mode.WHITELIST, defaults, Collections.emptyList(), lowercase, itemComment);
        }
    }

    public record FilterValue(Mode mode, List<String> whitelist, List<String> blacklist) {}

    /** Generic early Mixin gate; mod-specific subclasses only add their own compatibility checks. */
    public abstract static class BootstrapMixinPlugin implements IMixinConfigPlugin {

        private final BootstrapConfig config;
        private final String masterSwitch;
        private final Map<String, String> gates;

        protected BootstrapMixinPlugin(BootstrapConfig config, String masterSwitch, Map<String, String> gates) {
            this.config = config;
            this.masterSwitch = masterSwitch;
            this.gates = gates;
        }

        protected boolean modMajorVersion(String modId, int major) {
            var file = FMLLoader.getLoadingModList().getModFileById(modId);
            return file != null && file.getMods().stream().anyMatch(mod -> mod.getModId().equals(modId) && mod.getVersion().getMajorVersion() == major);
        }

        @Override
        public boolean shouldApplyMixin(String target, String mixin) {
            if (!config.bool(masterSwitch)) return false;
            for (var gate : gates.entrySet()) if (mixin.startsWith(gate.getKey())) return config.bool(gate.getValue());
            return true;
        }

        @Override
        public void onLoad(String pkg) {}

        @Override
        public String getRefMapperConfig() {
            return null;
        }

        @Override
        public void acceptTargets(Set<String> own, Set<String> other) {}

        @Override
        public List<String> getMixins() {
            return null;
        }

        @Override
        public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}

        @Override
        public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    }
}
