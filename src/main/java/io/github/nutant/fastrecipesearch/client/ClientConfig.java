package io.github.nutant.fastrecipesearch.client;

import io.github.nutant.fastrecipesearch.Config;
import io.github.nutant.fastrecipesearch.SettingKey;
import io.github.nutant.fastrecipesearch.Settings;
import io.github.nutant.fastrecipesearch.config.BootstrapConfig.FilterValue;
import io.github.nutant.fastrecipesearch.config.BootstrapConfig.Mode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.ConfigGuiHandler.ConfigGuiFactory;
import net.minecraftforge.fml.ModLoadingContext;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Registered from the client mod constructor, never from the early Mixin plugin. */
public final class ClientConfig extends Screen {

    private final Component restart = text("restart");
    private final Screen parent;
    private Settings draft;

    public static void register() {
        ModLoadingContext.get().registerExtensionPoint(ConfigGuiFactory.class,
                () -> new ConfigGuiFactory(ClientConfig::open));
    }

    private static Screen open(Screen parent) {
        try {
            return new ClientConfig(parent, Config.readForEditing());
        } catch (RuntimeException e) {
            Config.LOGGER.error("Could not open recipe search settings", e);
            return new AlertScreen(() -> Minecraft.getInstance().setScreen(parent), text("title"), text("read_error"));
        }
    }

    private ClientConfig(Screen parent, Settings settings) {
        super(text("title"));
        this.parent = parent;
        draft = settings;
    }

    private static Component text(String key, Object... args) {
        return new net.minecraft.network.chat.TranslatableComponent("fastrecipesearch.config." + key, args);
    }

    @Override
    protected void init() {
        int x = width / 2 - 150;
        int y = height / 2 - 84;
        int row = 0;
        for (var setting : draft.booleans().entrySet()) {
            final var key = setting.getKey();
            toggle(x, y + row++ * 23, key, setting.getValue());
        }
        int filterY = y + row * 23 + 6;
        int filterRow = 0;
        for (var filter : FILTERS) filter(x, filterY + filterRow++ * 23, filter);
        int buttonsY = filterY + 64;
        addRenderableWidget(new Button(x, buttonsY, 147, 20, text("save"), b -> save()));
        addRenderableWidget(new Button(x + 153, buttonsY, 147, 20, CommonComponents.GUI_CANCEL, b -> onClose()));
    }

    private void toggle(int x, int y, SettingKey key, boolean value) {
        var button = CycleButton.onOffBuilder(value).create(x, y, 300, 20, text(key.translationKey),
                (b, v) -> draft.booleans().put(key, v));
        addRenderableWidget(button);
    }

    private record FilterKey(String key, java.util.function.Function<Settings, FilterValue> get,
                             java.util.function.BiFunction<Settings, FilterValue, Settings> set) {}

    private static final List<FilterKey> FILTERS = List.of(
            new FilterKey("types", Settings::types, Settings::withTypes),
            new FilterKey("classes", Settings::classes, Settings::withClasses));

    private void filter(int x, int y, FilterKey filterKey) {
        String key = filterKey.key();
        FilterValue current = filterKey.get().apply(draft);
        var mode = CycleButton.<Mode>builder(v -> text(v.name().toLowerCase(Locale.ROOT)))
                .withValues(Mode.values()).withInitialValue(current.mode())
                .create(x, y, 146, 20, text(key), (b, v) -> draft = filterKey.set().apply(draft,
                        new FilterValue(v, current.whitelist(), current.blacklist())));
        addRenderableWidget(mode);
        for (var listKey : List.of("whitelist", "blacklist")) {
            boolean white = listKey.equals("whitelist");
            var entries = white ? current.whitelist() : current.blacklist();
            var label = text(white ? "whitelist" : "blacklist");
            addRenderableWidget(new Button(x + (white ? 150 : 227), y, 73, 20, label, b -> minecraft.setScreen(new ListEditor(this,
                    text("list", text(key), label), key.equals("types"), entries, values -> {
                        var updated = new FilterValue(mode.getValue(), white ? values : current.whitelist(), white ? current.blacklist() : values);
                        draft = filterKey.set().apply(draft, updated);
                    }))));
        }
    }

    private void save() {
        try {
            Config.save(draft);
        } catch (RuntimeException e) {
            Config.LOGGER.error("Could not save recipe search settings", e);
            minecraft.setScreen(new AlertScreen(() -> minecraft.setScreen(this), title, text("save_error")));
            return;
        }
        minecraft.setScreen(new AlertScreen(this::onClose, title, text("saved")));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void render(PoseStack graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        drawCenteredString(graphics, font, title, width / 2, height / 2 - 103, 0xffffff);
        drawCenteredString(graphics, font, restart, width / 2, height / 2 + 48, 0xffcc66);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private static final class ListEditor extends Screen {

        private final Screen parent;
        private final boolean byType;
        private final Component help;
        private final Consumer<List<String>> apply;
        private String draft;
        private EditBox editor;

        ListEditor(Screen parent, Component title, boolean byType, List<String> entries, Consumer<List<String>> apply) {
            super(title);
            this.parent = parent;
            this.byType = byType;
            help = text(byType ? "type_help" : "class_help");
            this.apply = apply;
            draft = String.join(",", entries);
        }

        @Override
        protected void init() {
            int w = Math.min(width - 40, 540);
            editor = new EditBox(font, (width - w) / 2, 42, w, 20, title);
            editor.setMaxLength(Integer.MAX_VALUE);
            editor.setValue(draft);
            editor.setResponder(value -> draft = value);
            addRenderableWidget(editor);
            setInitialFocus(editor);
            addRenderableWidget(new Button(width / 2 - 150, height - 30, 147, 20, CommonComponents.GUI_DONE, b -> done()));
            addRenderableWidget(new Button(width / 2 + 3, height - 30, 147, 20, CommonComponents.GUI_CANCEL, b -> onClose()));
        }

        private void done() {
            var entries = java.util.Arrays.stream(draft.split(",")).map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
            if (byType) {
                for (String id : entries) {
                    if (ResourceLocation.tryParse(id.toLowerCase(Locale.ROOT)) == null) {
                        minecraft.setScreen(new AlertScreen(() -> minecraft.setScreen(this), title, text("invalid", id)));
                        return;
                    }
                }
            }
            apply.accept(entries);
            onClose();
        }

        @Override
        public void tick() {
            editor.tick();
        }

        @Override
        public void onClose() {
            minecraft.setScreen(parent);
        }

        @Override
        public void render(PoseStack graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics);
            drawCenteredString(graphics, font, title, width / 2, 10, 0xffffff);
            drawCenteredString(graphics, font, help, width / 2, 25, 0xcccccc);
            super.render(graphics, mouseX, mouseY, partialTick);
        }
    }
}
