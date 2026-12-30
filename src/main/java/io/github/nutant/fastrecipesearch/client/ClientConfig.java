package io.github.nutant.fastrecipesearch.client;

import io.github.nutant.fastrecipesearch.Config;
import io.github.nutant.fastrecipesearch.SettingKey;
import io.github.nutant.fastrecipesearch.Settings;
import io.github.nutant.fastrecipesearch.config.BootstrapConfig.FilterValue;
import io.github.nutant.fastrecipesearch.config.BootstrapConfig.Mode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.fml.ModLoadingContext;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Registered from the client mod constructor, never from the early Mixin plugin. */
public final class ClientConfig extends Screen {

    private final Component restart = text("restart");
    private final Screen parent;
    private Settings draft;

    public static void register() {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenFactory.class,
                () -> new ConfigScreenFactory(ClientConfig::open));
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
        return Component.translatable("fastrecipesearch.config." + key, args);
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
        addRenderableWidget(Button.builder(text("save"), b -> save()).bounds(x, buttonsY, 147, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(x + 153, buttonsY, 147, 20).build());
    }

    private void toggle(int x, int y, SettingKey key, boolean value) {
        var button = CycleButton.onOffBuilder(value).create(x, y, 300, 20, text(key.translationKey),
                (b, v) -> draft.booleans().put(key, v));
        button.setTooltip(Tooltip.create(text(key.translationKey + ".hint")));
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
        mode.setTooltip(Tooltip.create(text(key + ".hint")));
        addRenderableWidget(mode);
        for (var listKey : List.of("whitelist", "blacklist")) {
            boolean white = listKey.equals("whitelist");
            var entries = white ? current.whitelist() : current.blacklist();
            var label = text(white ? "whitelist" : "blacklist");
            addRenderableWidget(Button.builder(label, b -> minecraft.setScreen(new ListEditor(this,
                    text("list", text(key), label), key.equals("types"), entries, values -> {
                        var updated = new FilterValue(mode.getValue(), white ? values : current.whitelist(), white ? current.blacklist() : values);
                        draft = filterKey.set().apply(draft, updated);
                    }))).bounds(x + (white ? 150 : 227), y, 73, 20).build());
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
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 103, 0xffffff);
        graphics.drawCenteredString(font, restart, width / 2, height / 2 + 48, 0xffcc66);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private static final class ListEditor extends Screen {

        private final Screen parent;
        private final boolean byType;
        private final Component help;
        private final Consumer<List<String>> apply;
        private String draft;
        private MultiLineEditBox editor;

        ListEditor(Screen parent, Component title, boolean byType, List<String> entries, Consumer<List<String>> apply) {
            super(title);
            this.parent = parent;
            this.byType = byType;
            help = text(byType ? "type_help" : "class_help");
            this.apply = apply;
            draft = String.join("\n", entries);
        }

        @Override
        protected void init() {
            int w = Math.min(width - 40, 540);
            editor = new MultiLineEditBox(font, (width - w) / 2, 42, w, height - 82, Component.empty(), title);
            editor.setValue(draft);
            editor.setValueListener(value -> draft = value);
            addRenderableWidget(editor);
            setInitialFocus(editor);
            addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> done()).bounds(width / 2 - 150, height - 30, 147, 20).build());
            addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(width / 2 + 3, height - 30, 147, 20).build());
        }

        private void done() {
            var entries = draft.lines().map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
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
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics);
            graphics.drawCenteredString(font, title, width / 2, 10, 0xffffff);
            graphics.drawCenteredString(font, help, width / 2, 25, 0xcccccc);
            super.render(graphics, mouseX, mouseY, partialTick);
        }
    }
}
