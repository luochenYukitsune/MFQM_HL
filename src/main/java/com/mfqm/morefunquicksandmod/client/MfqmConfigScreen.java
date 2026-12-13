package com.mfqm.morefunquicksandmod.client;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig.YsmMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.controls.KeyBindsScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.IConfigEvent;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/** In-game editor for the config files Forge has loaded for the current client/world. */
public final class MfqmConfigScreen extends Screen {
    private static final String LANG = "mfqm.configuration.";
    private final Screen parent;
    private final Map<Section, Button> sections = new EnumMap<>(Section.class);
    private final Map<Section, Component> unavailable = new EnumMap<>(Section.class);

    public MfqmConfigScreen(Screen parent) {
        super(Component.translatable(LANG + "title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int menuWidth = Math.min(290, width - 24);
        int x = (width - menuWidth) / 2;
        int y = Math.max(32, height / 2 - 88);
        unavailable.clear();
        for (Section section : Section.values()) {
            sections.put(section, addRenderableWidget(Button.builder(section.title(), button -> {
                Editor editor = openSection(section);
                if (editor != null) minecraft.setScreen(editor);
            }).bounds(x, y, menuWidth, 20).build()));
            y += 42;
        }
        addRenderableWidget(Button.builder(Component.translatable("controls.keybinds.title"),
                button -> minecraft.setScreen(new KeyBindsScreen(this, minecraft.options)))
                .bounds(x, y, menuWidth, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(x, height - 29, menuWidth, 20).build());
        updateSections();
    }

    Button sectionButton(Section section) {
        return sections.get(section);
    }

    Editor openSection(Section section) {
        Binding binding = section.access(minecraft).binding();
        if (binding == null) return null;
        try {
            Editor editor = new Editor(this, binding);
            if (binding.currentOnClient(minecraft)) return editor;
        } catch (IllegalStateException | NullPointerException failure) {
            // Forge can detach the loaded spec on the server thread while the editor reads it.
            if (binding.currentOnClient(minecraft)) throw failure;
        }
        updateSections();
        return null;
    }

    private void updateSections() {
        for (var entry : sections.entrySet()) {
            Section section = entry.getKey();
            Component reason = section.access(minecraft).reason();
            Button button = entry.getValue();
            button.active = reason == null;
            if (!Objects.equals(unavailable.put(section, reason), reason)) {
                button.setTooltip(reason == null ? null : Tooltip.create(reason));
            }
        }
    }

    @Override
    public void tick() {
        updateSections();
    }

    @Override
    public Component getNarrationMessage() {
        var message = title.copy();
        unavailable.forEach((section, reason) -> {
            if (reason != null) message.append(". ").append(section.title()).append(": ").append(reason);
        });
        return message;
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderBackground(gui);
        gui.drawCenteredString(font, title, width / 2, Math.max(12, height / 2 - 108), 0xFFFFFF);
        super.render(gui, mouseX, mouseY, partialTick);
        unavailable.forEach((section, reason) -> {
            if (reason == null) return;
            Button button = sectionButton(section);
            int y = button.getY() + 22;
            for (var line : font.split(reason, button.getWidth())) {
                gui.drawCenteredString(font, line, width / 2, y, 0xBBBBBB);
                y += font.lineHeight;
            }
        });
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    enum Section {
        CLIENT(ModConfig.Type.CLIENT, com.mfqm.morefunquicksandmod.ModConfig.CLIENT_SPEC),
        COMMON(ModConfig.Type.COMMON, com.mfqm.morefunquicksandmod.ModConfig.COMMON_SPEC),
        SERVER(ModConfig.Type.SERVER, com.mfqm.morefunquicksandmod.ModConfig.SERVER_SPEC);

        private final ModConfig.Type type;
        final ForgeConfigSpec spec;

        Section(ModConfig.Type type, ForgeConfigSpec spec) {
            this.type = type;
            this.spec = spec;
        }

        Component title() {
            return Component.translatable(LANG + "section.mfqm." + type.extension() + ".toml.title");
        }

        private Access access(Minecraft game) {
            IntegratedServer server = null;
            if (this == SERVER) {
                var connection = game.getConnection();
                if (connection != null && !connection.getConnection().isMemoryConnection()) {
                    return Access.disabled("remote_server");
                }
                server = game.getSingleplayerServer();
                if (connection == null || !connection.getConnection().isConnected()
                        || server == null || !activeServer(server)) {
                    return Access.disabled("local_world_required");
                }
            }
            ModConfig config = trackedConfig();
            // Forge also attaches in-memory config data during a remote server's login handshake.
            if (config == null || !spec.isLoaded()
                    || !(config.getConfigData() instanceof CommentedFileConfig file)) {
                return Access.disabled("not_loaded");
            }
            return new Access(new Binding(this, config, file, server), null);
        }

        private ModConfig trackedConfig() {
            // getConfigFileName() actually resolves the full loaded path and is not safe on an unloaded spec.
            var configs = ConfigTracker.INSTANCE.configSets().get(type);
            synchronized (configs) {
                for (ModConfig config : configs) {
                    if (config.getSpec() == spec && MFQM.MOD_ID.equals(config.getModId())) return config;
                }
            }
            return null;
        }

        List<Setting> settings() {
            List<Setting> settings = new ArrayList<>();
            collect(spec.getValues(), settings);
            return settings;
        }

        private void collect(UnmodifiableConfig values, List<Setting> settings) {
            // Leaf values first, then subcategories, so each group keeps a single heading.
            for (var entry : values.entrySet()) {
                if (entry.getRawValue() instanceof ForgeConfigSpec.ConfigValue<?> value) {
                    ForgeConfigSpec.ValueSpec rules = spec.getSpec().get(value.getPath());
                    settings.add(new Setting(value, rules));
                }
            }
            for (var entry : values.entrySet()) {
                if (entry.getRawValue() instanceof UnmodifiableConfig nested) collect(nested, settings);
            }
        }
    }

    private record Access(Binding binding, Component reason) {
        private static Access disabled(String reason) {
            return new Access(null, status(reason));
        }
    }

    private static boolean activeServer(IntegratedServer server) {
        return server.isRunning() && !server.isStopped() && ServerLifecycleHooks.getCurrentServer() == server;
    }

    private record Binding(Section section, ModConfig config, CommentedFileConfig file, IntegratedServer server) {
        boolean current() {
            return section.spec.isLoaded() && config.getConfigData() == file
                    && (server == null || activeServer(server));
        }

        boolean currentOnClient(Minecraft game) {
            if (!current()) return false;
            if (server == null) return true;
            var connection = game.getConnection();
            return game.getSingleplayerServer() == server && connection != null
                    && connection.getConnection().isMemoryConnection() && connection.getConnection().isConnected();
        }

        Component apply(Map<Setting, Object> changes) {
            if (!current()) return status("context_changed");
            Map<Setting, Object> previous = new LinkedHashMap<>();
            try {
                for (var change : changes.entrySet()) {
                    var setting = change.getKey();
                    Object old = setting.value().get();
                    if (!Objects.equals(old, change.getValue())) previous.put(setting, old);
                }
                for (var setting : previous.keySet()) setting.write(changes.get(setting));
                section.spec.save();
            } catch (RuntimeException failure) {
                // Forge uses synchronous autosave. A failed write can change the live value before
                // throwing; restore the previous values and invalidate any stale ConfigValue cache.
                for (var original : previous.entrySet()) {
                    try {
                        original.getKey().write(original.getValue());
                    } catch (RuntimeException rollbackFailure) {
                        failure.addSuppressed(rollbackFailure);
                    }
                }
                section.spec.afterReload();
                MFQM.LOGGER.error("Could not save MFQM {} config", section.type, failure);
                return status("save_failed");
            }
            section.spec.afterReload();
            // Forge's watcher also reloads the file; dispatch explicitly for immediate runtime
            // sync on the authoritative server thread, even when the watcher is not running.
            try {
                ModList.get().getModContainerById(MFQM.MOD_ID).orElseThrow()
                        .dispatchConfigEvent(IConfigEvent.reloading(config));
            } catch (RuntimeException failure) {
                MFQM.LOGGER.error("Saved MFQM {} config, but the reload event failed", section.type, failure);
            }
            return null;
        }
    }

    record Setting(ForgeConfigSpec.ConfigValue<?> value, ForgeConfigSpec.ValueSpec rules) {
        private static final Pattern DECIMAL = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");

        List<String> path() {
            return value.getPath();
        }

        String key() {
            List<String> path = path();
            return LANG + path.get(path.size() - 1);
        }

        private Component label() {
            return Component.translatable(key());
        }

        private Component help() {
            var help = label().copy().append("\n").append(Component.translatableWithFallback(key() + ".tooltip",
                    Objects.requireNonNullElse(rules.getComment(), "")));
            var range = rules.getRange();
            if (range != null) {
                help.append("\n").append(Component.translatable(LANG + "forge.range",
                        range.getMin().toString(), range.getMax().toString()));
            }
            return help;
        }

        Object parseNumber(String text) {
            try {
                String input = text.trim();
                if (value instanceof ForgeConfigSpec.IntValue) {
                    int number = Integer.parseInt(input);
                    return rules.test(number) ? number : null;
                }
                if (value instanceof ForgeConfigSpec.DoubleValue && DECIMAL.matcher(input).matches()) {
                    double number = Double.parseDouble(input);
                    return Double.isFinite(number) && rules.test(number) ? number : null;
                }
            } catch (NumberFormatException ignored) {
                // A partially typed or overflowing number is invalid, not a value to clamp or save.
            }
            return null;
        }

        private void write(Object replacement) {
            if (!rules.test(replacement)) throw new IllegalArgumentException("Invalid config value: " + path());
            if (value instanceof ForgeConfigSpec.BooleanValue flag) flag.set((Boolean) replacement);
            else if (value instanceof ForgeConfigSpec.IntValue integer) integer.set((Integer) replacement);
            else if (value instanceof ForgeConfigSpec.DoubleValue decimal) decimal.set((Double) replacement);
            else if (value instanceof ForgeConfigSpec.EnumValue<?> choice) writeChoice(choice, replacement);
            else throw new IllegalStateException("Unsupported config value: " + path());
        }

        private static <E extends Enum<E>> void writeChoice(ForgeConfigSpec.EnumValue<E> choice, Object replacement) {
            choice.set(choice.get().getDeclaringClass().cast(replacement));
        }
    }

    private static Component status(String key) {
        return Component.translatable(LANG + "forge." + key);
    }

    static final class Editor extends Screen {
        private final MfqmConfigScreen parent;
        private final Binding binding;
        private final Map<Setting, Draft> drafts = new LinkedHashMap<>();
        private OptionList rows;
        private Button done;
        private Button cancel;
        private CompletableFuture<Component> pending;
        private Component failure;
        private boolean expired;

        private Editor(MfqmConfigScreen parent, Binding binding) {
            super(binding.section().title());
            this.parent = parent;
            this.binding = binding;
            for (Setting setting : binding.section().settings()) {
                drafts.put(setting, new Draft(setting.value().get()));
            }
        }

        @Override
        protected void init() {
            double scroll = rows == null ? 0 : rows.getScrollAmount();
            rows = addRenderableWidget(new OptionList());
            rows.setScrollAmount(scroll);
            int buttonWidth = Math.min(150, (width - 30) / 2);
            done = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> save())
                    .bounds(width / 2 - buttonWidth - 4, height - 28, buttonWidth, 20).build());
            cancel = addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                    .bounds(width / 2 + 4, height - 28, buttonWidth, 20).build());
            refreshControls();
        }

        List<SettingRow> settingRows() {
            return rows.children().stream().filter(SettingRow.class::isInstance).map(SettingRow.class::cast).toList();
        }

        private Map<Setting, Object> changes() {
            Map<Setting, Object> changes = new LinkedHashMap<>();
            drafts.forEach((setting, draft) -> {
                if (!Objects.equals(draft.original, draft.candidate)) changes.put(setting, draft.candidate);
            });
            return changes;
        }

        private void save() {
            refreshControls();
            if (!done.active) return;
            var changes = changes();
            if (changes.isEmpty()) {
                onClose();
                return;
            }
            failure = null;
            if (binding.server() == null) {
                completed(binding.apply(changes));
            } else {
                pending = binding.server().submit(() -> binding.apply(changes)).exceptionally(error -> {
                    MFQM.LOGGER.error("Could not apply MFQM server config", error);
                    return status("save_failed");
                });
                refreshControls();
            }
        }

        private void completed(Component result) {
            if (result == null) onClose();
            else {
                failure = result;
                refreshControls();
                triggerImmediateNarration(true);
            }
        }

        private void refreshControls() {
            expired |= !binding.currentOnClient(minecraft);
            boolean editing = !expired && pending == null;
            done.active = editing && !hasInvalidValue();
            cancel.active = pending == null;
            for (Row row : rows.children()) {
                if (row instanceof SettingRow option) {
                    option.control.active = editing;
                    if (option.control instanceof EditBox box) box.setEditable(editing);
                }
            }
        }

        private boolean hasInvalidValue() {
            return drafts.values().stream().anyMatch(draft -> draft.candidate == null);
        }

        private Component footer() {
            if (expired) return status("context_changed");
            if (pending != null) return status("saving");
            if (hasInvalidValue()) return status("invalid_number");
            return failure;
        }

        private void showHelp(Component help) {
            setTooltipForNextRenderPass(help);
        }

        @Override
        public Component getNarrationMessage() {
            Component footer = footer();
            return footer == null ? title : title.copy().append(". ").append(footer);
        }

        @Override
        public void tick() {
            if (pending != null && (pending.isDone() || !binding.currentOnClient(minecraft))) {
                var result = pending;
                pending = null;
                completed(binding.currentOnClient(minecraft) ? result.join() : status("context_changed"));
            }
            refreshControls();
            for (Row row : rows.children()) {
                if (row instanceof SettingRow option && option.control instanceof EditBox box) box.tick();
            }
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
                int page = height - 85;
                rows.setScrollAmount(rows.getScrollAmount() + (keyCode == GLFW.GLFW_KEY_PAGE_DOWN ? page : -page));
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        @Override
        public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
            renderBackground(gui);
            super.render(gui, mouseX, mouseY, partialTick);
            gui.drawCenteredString(font, title, width / 2, 13, 0xFFFFFF);
            Component footer = footer();
            if (footer != null) {
                int y = height - 49;
                for (var line : font.split(footer, width - 22)) {
                    gui.drawCenteredString(font, line, width / 2, y, pending == null ? 0xFFAAAA : 0xFFFFFF);
                    y += font.lineHeight;
                }
            }
        }

        @Override
        public void onClose() {
            if (pending == null) minecraft.setScreen(parent);
        }

        private final class OptionList extends ContainerObjectSelectionList<Row> {
            private OptionList() {
                super(Editor.this.minecraft, Editor.this.width, Editor.this.height, 31, Editor.this.height - 52, 24);
                setRenderBackground(false);
                setRenderTopAndBottom(false);
                List<String> group = List.of();
                for (var entry : drafts.entrySet()) {
                    Setting setting = entry.getKey();
                    List<String> path = setting.path();
                    List<String> category = path.subList(0, path.size() - 1);
                    if (!category.equals(group)) {
                        group = category;
                        if (!group.isEmpty()) addEntry(new Heading(font, Component.translatable(LANG + group.get(group.size() - 1))));
                    }
                    addEntry(new SettingRow(Editor.this, setting, entry.getValue()));
                }
            }

            @Override
            public int getRowWidth() {
                return Math.min(440, width - 36);
            }

            @Override
            protected int getScrollbarPosition() {
                return (width + getRowWidth()) / 2 + 4;
            }

            @Override
            protected void renderList(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
                gui.enableScissor(0, y0, width, y1);
                try {
                    super.renderList(gui, mouseX, mouseY >= y0 && mouseY < y1 ? mouseY : -1, partialTick);
                } finally {
                    gui.disableScissor();
                }
            }
        }
    }

    private static final class Draft {
        private final Object original;
        private Object candidate;
        private String text;

        private Draft(Object value) {
            original = candidate = value;
            text = value.toString();
        }
    }

    private abstract static class Row extends ContainerObjectSelectionList.Entry<Row> {
        @Override
        public abstract List<AbstractWidget> children();

        @Override
        public List<AbstractWidget> narratables() {
            return children();
        }
    }

    private static final class Heading extends Row {
        private final Font font;
        private final Component label;

        private Heading(Font font, Component label) {
            this.font = font;
            this.label = label;
        }

        @Override
        public List<AbstractWidget> children() {
            return List.of();
        }

        @Override
        public void render(GuiGraphics gui, int index, int y, int x, int rowWidth, int rowHeight,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            gui.drawString(font, label, x, y + 7, 0xFFD879);
        }
    }

    static final class SettingRow extends Row {
        private final Editor editor;
        final Setting setting;
        final AbstractWidget control;
        private final Component label;
        private final Component help;

        private SettingRow(Editor editor, Setting setting, Draft draft) {
            this.editor = editor;
            this.setting = setting;
            label = setting.label();
            help = setting.help();
            if (draft.original instanceof YsmMode) {
                control = Button.builder(modeLabel(draft), button -> {
                    var modes = YsmMode.values();
                    draft.candidate = modes[(((YsmMode) draft.candidate).ordinal() + 1) % modes.length];
                    button.setMessage(modeLabel(draft));
                }).createNarration(ignored -> AbstractWidget.wrapDefaultNarrationMessage(
                        label.copy().append(": ").append(modeLabel(draft))))
                        .size(82, 20).build();
            } else if (draft.original instanceof Boolean) {
                control = Button.builder(onOff((Boolean) draft.candidate), button -> {
                    draft.candidate = !((Boolean) draft.candidate);
                    button.setMessage(onOff((Boolean) draft.candidate));
                }).createNarration(ignored -> AbstractWidget.wrapDefaultNarrationMessage(
                        label.copy().append(": ").append(onOff((Boolean) draft.candidate))))
                        .size(82, 20).build();
            } else {
                EditBox field = new EditBox(editor.getMinecraft().font, 0, 0, 82, 20, label);
                field.setMaxLength(32);
                field.setValue(draft.text);
                field.setTextColor(draft.candidate == null ? 0xFF7777 : 0xE0E0E0);
                field.setResponder(text -> {
                    draft.text = text;
                    draft.candidate = setting.parseNumber(text);
                    field.setTextColor(draft.candidate == null ? 0xFF7777 : 0xE0E0E0);
                    editor.refreshControls();
                });
                control = field;
            }
            control.setTooltip(Tooltip.create(help));
        }

        private static Component modeLabel(Draft draft) {
            return Component.translatable(LANG + "ysmCompatibility." + ((YsmMode) draft.candidate).name());
        }

        private static Component onOff(boolean enabled) {
            return enabled ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
        }

        @Override
        public List<AbstractWidget> children() {
            return List.of(control);
        }

        @Override
        public void render(GuiGraphics gui, int index, int y, int x, int rowWidth, int rowHeight,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            Font font = editor.getMinecraft().font;
            int labelWidth = rowWidth - control.getWidth() - 8;
            String text = label.getString();
            if (font.width(label) > labelWidth) text = font.plainSubstrByWidth(text, labelWidth - font.width("…")) + "…";
            gui.drawString(font, text, x, y + 6, control.active ? 0xFFFFFF : 0xA0A0A0);
            control.setX(x + rowWidth - control.getWidth());
            control.setY(y);
            control.render(gui, mouseX, mouseY, partialTick);
            if (hovered && mouseX >= x && mouseX < x + labelWidth) {
                editor.showHelp(help);
            }
        }
    }
}
