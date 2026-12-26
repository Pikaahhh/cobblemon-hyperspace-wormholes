package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.GameplayConfig;
import dev.hyperspacewormholes.wormholes.ride.UltraBeasts;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

/** The settings screen for the mod's gameplay config. */
public final class GameplayConfigScreen extends Screen {
    private static final String KEY = "config.hyperspace_wormholes.";
    private static final int ROW = 24, BOX_WIDTH = 64, ROW_WIDTH = 340, BUTTON_WIDTH = 100, FOOTER = 58, HEADER = 34, TIP_WIDTH = 240;

    private final Screen parent;
    private final List<Runnable> readers = new ArrayList<>();
    private GameplayConfig shown;
    private Rows rows;

    public GameplayConfigScreen(Screen parent) {
        super(Component.translatable(KEY + "title"));
        this.parent = parent;
        shown = copy(GameplayConfig.local());
    }

    private static GameplayConfig copy(GameplayConfig from) {
        GameplayConfig to = GameplayConfig.defaults();
        to.hoopaPity = from.hoopaPity;
        to.necrozmaPity = from.necrozmaPity;
        to.wormholeShinyOneIn = from.wormholeShinyOneIn.copy();
        to.wormholeRingWeights = from.wormholeRingWeights.clone();
        to.wormholeColourWeights = GameplayConfig.copyWeights(from.wormholeColourWeights);
        to.wormholeLegendaryChanceMultiplier = from.wormholeLegendaryChanceMultiplier;
        to.ultraBeastWorldWeights = GameplayConfig.copyWeights(from.ultraBeastWorldWeights);
        to.progressionBeatenUltraBeastWeight = from.progressionBeatenUltraBeastWeight;
        to.wormholeLegendaryShinyOneIn = from.wormholeLegendaryShinyOneIn;
        to.wormholeUltraBeastShinyOneIn = from.wormholeUltraBeastShinyOneIn;
        to.hyperspaceLegendaryShinyOneIn = from.hyperspaceLegendaryShinyOneIn;
        to.sparklingPowerMultiplier = from.sparklingPowerMultiplier;
        to.alphaPowerMultiplier = from.alphaPowerMultiplier;
        to.humungoPowerMultiplier = from.humungoPowerMultiplier;
        to.teensyPowerMultiplier = from.teensyPowerMultiplier;
        to.itemPowerMultiplier = from.itemPowerMultiplier;
        to.bigHaulPowerMultiplier = from.bigHaulPowerMultiplier;
        to.encounterPowerMultiplier = from.encounterPowerMultiplier;
        to.catchingPowerMultiplier = from.catchingPowerMultiplier;
        to.distortionStarWeights = from.distortionStarWeights.clone();
        to.standardDistortionStarWeights = from.standardDistortionStarWeights.clone();
        to.bossCatches = from.bossCatches;
        to.cosmogSummon = from.cosmogSummon;
        to.legendaryMonuments = from.legendaryMonuments;
        to.showModeScreen = from.showModeScreen;
        return to;
    }

    @Override
    protected void init() {
        readers.clear();
        rows = addRenderableWidget(new Rows(minecraft, width, height - HEADER - FOOTER, HEADER));
        GameplayConfig config = shown;
        heading("modes", null);
        toggle("showModeScreen", config.showModeScreen, value -> shown.showModeScreen = value);
        heading("bosses", null);
        wholeNumber("hoopaPity", config.hoopaPity, value -> shown.hoopaPity = value);
        wholeNumber("necrozmaPity", config.necrozmaPity, value -> shown.necrozmaPity = value);
        heading("wormholes", null);
        for (int i = 0; i < GameplayConfig.RING_TIERS; i++) {
            int rings = i;
            decimal("shiny" + rings, config.wormholeShinyOneIn.get(rings), value -> shown.wormholeShinyOneIn.set(rings, value));
        }
        decimal("legendaryShiny", config.wormholeLegendaryShinyOneIn, value -> shown.wormholeLegendaryShinyOneIn = value);
        decimal("ultraBeastShiny", config.wormholeUltraBeastShinyOneIn, value -> shown.wormholeUltraBeastShinyOneIn = value);
        heading("rarity", tip("rarity"));
        decimal("legendaryChance", config.wormholeLegendaryChanceMultiplier, value -> shown.wormholeLegendaryChanceMultiplier = value);
        for (String colour : GameplayConfig.COLOURS) {
            decimal("colour." + colour, config.colourWeight(colour), value -> shown.wormholeColourWeights.put(colour, value));
        }
        for (int i = 0; i < GameplayConfig.RING_TIERS; i++) {
            int rings = i;
            decimal("rings" + rings, config.wormholeRingWeights[rings], value -> shown.wormholeRingWeights[rings] = value);
        }
        heading("ultraBeasts", tip("ultraBeasts"));
        for (String beast : ultraBeasts(config)) {
            Component name = Component.translatableWithFallback("cobblemon.species." + beast + ".name", beast);
            decimal(name, Component.translatable(KEY + "ultraBeast.tip", name), config.ultraBeastWeight(beast),
                    value -> shown.ultraBeastWorldWeights.put(beast, value));
        }
        decimal("progressionBeatenUltraBeast", config.progressionBeatenUltraBeastWeight,
                value -> shown.progressionBeatenUltraBeastWeight = value);
        heading("legendaries", tip("legendaries"));
        toggle("bossCatches", config.bossCatches, value -> shown.bossCatches = value);
        toggle("cosmogSummon", config.cosmogSummon, value -> shown.cosmogSummon = value);
        monuments(config);
        heading("hyperspace", null);
        decimal("hyperspaceLegendaryShiny", config.hyperspaceLegendaryShinyOneIn, value -> shown.hyperspaceLegendaryShinyOneIn = value);
        heading("standardStars", tip("standardStars"));
        for (int i = 0; i < GameplayConfig.STARS; i++) {
            int star = i;
            wholeNumber(Component.translatable(KEY + "star", star + 1), Component.translatable(KEY + "standardStar.tip", star + 1),
                    config.standardDistortionStarWeights[star], value -> shown.standardDistortionStarWeights[star] = value);
        }
        heading("stars", tip("stars"));
        for (int i = 0; i < GameplayConfig.STARS; i++) {
            int star = i;
            wholeNumber(Component.translatable(KEY + "star", star + 1), Component.translatable(KEY + "star.tip", star + 1),
                    config.distortionStarWeights[star], value -> shown.distortionStarWeights[star] = value);
        }
        heading("donuts", tip("donuts"));
        decimal("sparkling", config.sparklingPowerMultiplier, value -> shown.sparklingPowerMultiplier = value);
        decimal("alpha", config.alphaPowerMultiplier, value -> shown.alphaPowerMultiplier = value);
        decimal("humungo", config.humungoPowerMultiplier, value -> shown.humungoPowerMultiplier = value);
        decimal("teensy", config.teensyPowerMultiplier, value -> shown.teensyPowerMultiplier = value);
        decimal("item", config.itemPowerMultiplier, value -> shown.itemPowerMultiplier = value);
        decimal("bigHaul", config.bigHaulPowerMultiplier, value -> shown.bigHaulPowerMultiplier = value);
        decimal("encounter", config.encounterPowerMultiplier, value -> shown.encounterPowerMultiplier = value);
        decimal("catching", config.catchingPowerMultiplier, value -> shown.catchingPowerMultiplier = value);

        int y = height - FOOTER + 8, left = width / 2 - BUTTON_WIDTH * 3 / 2 - 4;
        addRenderableWidget(Button.builder(Component.translatable(KEY + "reset"), b -> {
            shown = GameplayConfig.defaults();
            rebuildWidgets();
        }).bounds(left, y, BUTTON_WIDTH, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(left + BUTTON_WIDTH + 4, y, BUTTON_WIDTH, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
            readers.forEach(Runnable::run);
            GameplayConfig.save(shown, minecraft.getConnection() == null || minecraft.hasSingleplayerServer());
            onClose();
        }).bounds(left + (BUTTON_WIDTH + 4) * 2, y, BUTTON_WIDTH, 20).build());
    }

    private static Component tip(String name) {
        return Component.translatable(KEY + name + ".tip");
    }

    private static List<String> ultraBeasts(GameplayConfig config) {
        List<String> names = new ArrayList<>(GameplayConfig.ULTRA_BEASTS);
        for (String name : config.ultraBeastWorldWeights.keySet()) {
            if (!names.contains(name)) names.add(name);
        }
        for (UltraBeasts.Beast beast : UltraBeasts.table()) {
            if (beast.fromWormholes() && !names.contains(beast.name())) names.add(beast.name());
        }
        return names;
    }

    private void heading(String name, @Nullable Component tip) {
        Component label = Component.translatable(KEY + name)
                .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD, ChatFormatting.UNDERLINE);
        rows.add(new Row(label, null, tip));
    }

    private void wholeNumber(String name, int value, IntConsumer set) {
        wholeNumber(Component.translatable(KEY + name), tip(name), value, set);
    }

    private void wholeNumber(Component label, @Nullable Component tip, int value, IntConsumer set) {
        EditBox box = box(label, String.valueOf(value), "[0-9]*");
        readers.add(() -> {
            try {
                set.accept(Integer.parseInt(box.getValue()));
            } catch (NumberFormatException ignored) {
            }
        });
        rows.add(new Row(label, box, tip));
    }

    private void decimal(String name, double value, DoubleConsumer set) {
        decimal(Component.translatable(KEY + name), tip(name), value, set);
    }

    private void decimal(Component label, @Nullable Component tip, double value, DoubleConsumer set) {
        String opened = value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.ROOT, "%.2f", value);
        EditBox box = box(label, opened, "[0-9]*[.]?[0-9]*");
        readers.add(() -> {
            if (box.getValue().equals(opened)) return;
            try {
                set.accept(Double.parseDouble(box.getValue()));
            } catch (NumberFormatException ignored) {
            }
        });
        rows.add(new Row(label, box, tip));
    }

    private EditBox box(Component label, String value, String allowed) {
        EditBox box = new EditBox(font, 0, 0, BOX_WIDTH, 18, label);
        box.setMaxLength(9);
        box.setValue(value);
        box.setFilter(text -> text.matches(allowed));
        return box;
    }

    private void toggle(String name, boolean value, Consumer<Boolean> set) {
        boolean[] on = {value};
        Button button = Button.builder(CommonComponents.optionStatus(value), b -> {
            on[0] = !on[0];
            b.setMessage(CommonComponents.optionStatus(on[0]));
        }).size(BOX_WIDTH, 18).build();
        readers.add(() -> set.accept(on[0]));
        rows.add(new Row(Component.translatable(KEY + name), button, tip(name)));
    }

    private void monuments(GameplayConfig config) {
        boolean[] both = {!config.leaveToMonuments()};
        Button button = Button.builder(monumentsLabel(both[0]), b -> {
            both[0] = !both[0];
            b.setMessage(monumentsLabel(both[0]));
        }).size(BOX_WIDTH, 18).build();
        readers.add(() -> shown.legendaryMonuments = both[0] ? GameplayConfig.BOTH : GameplayConfig.MONUMENTS);
        rows.add(new Row(Component.translatable(KEY + "monuments"), button, tip("monuments")));
    }

    private static Component monumentsLabel(boolean both) {
        return Component.translatable(KEY + (both ? "monuments.both" : "monuments.leave"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFF);
        graphics.drawCenteredString(font, Component.translatable(KEY + "server").withStyle(ChatFormatting.GRAY), width / 2, 20, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    private final class Row extends ContainerObjectSelectionList.Entry<Row> {
        private final Component label;
        private final AbstractWidget widget;
        private final Component tip;

        private Row(Component label, @Nullable AbstractWidget widget, @Nullable Component tip) {
            this.label = label;
            this.widget = widget;
            this.tip = tip;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX, int mouseY,
                           boolean hovered, float partialTick) {
            graphics.drawString(font, label, left, top + 6, 0xFFFFFF);
            if (tip != null && hovered && mouseX >= left && mouseX < left + font.width(label)) {
                setTooltipForNextRenderPass(font.split(tip, TIP_WIDTH));
            }
            if (widget == null) return;
            widget.setPosition(left + width - BOX_WIDTH, top + 1);
            widget.render(graphics, mouseX, mouseY, partialTick);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return widget == null ? List.of() : List.of(widget);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return widget == null ? List.of() : List.of(widget);
        }
    }

    private final class Rows extends ContainerObjectSelectionList<Row> {
        private Rows(Minecraft minecraft, int width, int height, int top) {
            super(minecraft, width, height, top, ROW);
        }

        private void add(Row row) {
            addEntry(row);
        }

        @Override
        public int getRowWidth() {
            return ROW_WIDTH;
        }

        @Override
        protected int getScrollbarPosition() {
            return width / 2 + ROW_WIDTH / 2 + 8;
        }
    }
}
