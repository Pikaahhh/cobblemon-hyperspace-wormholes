package dev.hyperspacewormholes.wormholes.client;

import com.google.gson.Gson;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import dev.hyperspacewormholes.wormholes.ride.UltraBeasts;
import java.util.*;
import java.util.function.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.*;
import net.minecraft.server.MinecraftServer;

public final class GameplayConfigScreen extends Screen {
    private static final String LANG_KEY = "config.hyperspace_wormholes.";
    private static final String WHOLE = "[0-9]*";
    private static final String DECIMAL = "[0-9]*[.]?[0-9]*";
    private static final int BOX_WIDTH = 64, ROW_WIDTH = 340;
    private static final int BUTTON_WIDTH = 100, BUTTON_GAP = 4;
    private static final int FOOTER = 58;
    private static final int HEADER = 34;
    private static final int TITLE_TOP = 8, SUBTITLE_TOP = 20;
    private static final int ROW_HEIGHT = 24, WIDGET_HEIGHT = 18;
    private static final int TIP_WIDTH = 240;

    private final Screen parent;
    private final List<Runnable> savers = new ArrayList<>();
    private GameplayConfig config = copy(GameplayConfig.local());
    private Rows rows;

    public GameplayConfigScreen(Screen parent) {
        super(text("title"));
        this.parent = parent;
    }

    private static GameplayConfig copy(GameplayConfig from) {
        Gson gson = new Gson();
        return gson.fromJson(gson.toJson(from), GameplayConfig.class);
    }

    private static MutableComponent text(String name, Object... args) {
        return Component.translatable(LANG_KEY + name, args);
    }

    @Override
    protected void init() {
        // Resizing ends up here too and would lose whatever was typed
        savers.forEach(Runnable::run);
        savers.clear();
        rows = addRenderableWidget(new Rows(minecraft, width, height - HEADER - FOOTER, HEADER));
        addHeading("modes", false);
        addToggle("showModeScreen", config.showModeScreen, CommonComponents::optionStatus, value -> config.showModeScreen = value);
        addBossRows();
        addWormholeRows();
        addRarityRows();
        addUltraBeastRows();
        addLegendaryRows();
        addHyperspaceRows();
        addDonutRows();
        addButtons();
    }

    private void addBossRows() {
        addHeading("bosses", false);
        addNumber("hoopaPity", WHOLE, config.hoopaPity, value -> config.hoopaPity = (int) value);
        addNumber("necrozmaPity", WHOLE, config.necrozmaPity, value -> config.necrozmaPity = (int) value);
    }

    private void addWormholeRows() {
        addHeading("wormholes", false);
        for (int i = 0; i < GameplayConfig.RING_TIERS; i++) {
            int rings = i;
            addNumber("shiny" + rings, DECIMAL, config.wormholeShinyOneIn.get(rings),
                    value -> config.wormholeShinyOneIn.set(rings, value));
        }
        addNumber("legendaryShiny", DECIMAL, config.wormholeLegendaryShinyOneIn,
                value -> config.wormholeLegendaryShinyOneIn = value);
        addNumber("ultraBeastShiny", DECIMAL, config.wormholeUltraBeastShinyOneIn,
                value -> config.wormholeUltraBeastShinyOneIn = value);
    }

    private void addRarityRows() {
        addHeading("rarity", true);
        addNumber("legendaryChance", DECIMAL, config.wormholeLegendaryChanceMultiplier,
                value -> config.wormholeLegendaryChanceMultiplier = value);
        for (String colour : GameplayConfig.COLOURS) {
            addNumber("colour." + colour, DECIMAL, config.getColourWeight(colour),
                    value -> config.wormholeColourWeights.put(colour, value));
        }
        for (int i = 0; i < GameplayConfig.RING_TIERS; i++) {
            int rings = i;
            addNumber("rings" + rings, DECIMAL, config.wormholeRingWeights[rings],
                    value -> config.wormholeRingWeights[rings] = value);
        }
    }

    private void addUltraBeastRows() {
        addHeading("ultraBeasts", true);
        for (String beast : getUltraBeasts()) {
            Component name = Component.translatableWithFallback("cobblemon.species." + beast + ".name", beast);
            addNumber(name, text("ultraBeast.tip", name), DECIMAL, config.getUltraBeastWeight(beast),
                    value -> config.ultraBeastWorldWeights.put(beast, value));
        }
        addNumber("progressionBeatenUltraBeast", DECIMAL, config.progressionBeatenUltraBeastWeight,
                value -> config.progressionBeatenUltraBeastWeight = value);
    }

    private Set<String> getUltraBeasts() {
        Set<String> names = new LinkedHashSet<>(GameplayConfig.ULTRA_BEASTS);
        names.addAll(config.ultraBeastWorldWeights.keySet());
        for (UltraBeasts.Beast beast : UltraBeasts.table()) {
            if (beast.fromWormholes()) names.add(beast.name());
        }
        return names;
    }

    private void addLegendaryRows() {
        addHeading("legendaries", true);
        addToggle("bossCatches", config.bossCatches, CommonComponents::optionStatus, value -> config.bossCatches = value);
        addToggle("cosmogSummon", config.cosmogSummon, CommonComponents::optionStatus, value -> config.cosmogSummon = value);
        addToggle("monuments", !config.isMonumentsOnly(), both -> text(both ? "monuments.both" : "monuments.leave"),
                both -> config.legendaryMonuments = both ? GameplayConfig.BOTH : GameplayConfig.MONUMENTS);
    }

    private void addHyperspaceRows() {
        addHeading("hyperspace", false);
        addNumber("hyperspaceLegendaryShiny", DECIMAL, config.hyperspaceLegendaryShinyOneIn,
                value -> config.hyperspaceLegendaryShinyOneIn = value);
        addStarWeights("standardStar", config.standardDistortionStarWeights);
        addStarWeights("star", config.distortionStarWeights);
    }

    private void addStarWeights(String name, int[] weights) {
        addHeading(name + "s", true);
        for (int i = 0; i < GameplayConfig.STARS; i++) {
            int star = i;
            addNumber(text("star", star + 1), text(name + ".tip", star + 1), WHOLE, weights[star],
                    value -> weights[star] = (int) value);
        }
    }

    private void addDonutRows() {
        addHeading("donuts", true);
        addNumber("sparkling", DECIMAL, config.sparklingPowerMultiplier, value -> config.sparklingPowerMultiplier = value);
        addNumber("alpha", DECIMAL, config.alphaPowerMultiplier, value -> config.alphaPowerMultiplier = value);
        addNumber("humungo", DECIMAL, config.humungoPowerMultiplier, value -> config.humungoPowerMultiplier = value);
        addNumber("teensy", DECIMAL, config.teensyPowerMultiplier, value -> config.teensyPowerMultiplier = value);
        addNumber("item", DECIMAL, config.itemPowerMultiplier, value -> config.itemPowerMultiplier = value);
        addNumber("bigHaul", DECIMAL, config.bigHaulPowerMultiplier, value -> config.bigHaulPowerMultiplier = value);
        addNumber("encounter", DECIMAL, config.encounterPowerMultiplier, value -> config.encounterPowerMultiplier = value);
        addNumber("catching", DECIMAL, config.catchingPowerMultiplier, value -> config.catchingPowerMultiplier = value);
    }

    private void addButtons() {
        addButton(text("reset"), 0, b -> reset());
        addButton(CommonComponents.GUI_CANCEL, 1, b -> onClose());
        addButton(CommonComponents.GUI_DONE, 2, b -> {
            save();
            onClose();
        });
    }

    private void addButton(Component label, int column, Button.OnPress press) {
        int left = width / 2 - BUTTON_WIDTH * 3 / 2 - BUTTON_GAP;
        addRenderableWidget(Button.builder(label, press)
                .bounds(left + (BUTTON_WIDTH + BUTTON_GAP) * column, height - FOOTER + 8, BUTTON_WIDTH, 20).build());
    }

    private void reset() {
        savers.clear();
        config = GameplayConfig.defaults();
        rebuildWidgets();
    }

    private void save() {
        savers.forEach(Runnable::run);
        boolean ownWorld = minecraft.hasSingleplayerServer();
        GameplayConfig.save(config, minecraft.getConnection() == null || ownWorld);
        if (!ownWorld) return;
        MinecraftServer server = minecraft.getSingleplayerServer();
        server.execute(() -> server.getPlayerList().getPlayers().forEach(GameplayConfig::send));
    }

    private void addHeading(String name, boolean hasTip) {
        rows.add(new Row(text(name).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD, ChatFormatting.UNDERLINE),
                hasTip ? text(name + ".tip") : CommonComponents.EMPTY));
    }

    private void addNumber(String name, String allowed, double value, DoubleConsumer set) {
        addNumber(text(name), text(name + ".tip"), allowed, value, set);
    }

    private void addNumber(Component label, Component tip, String allowed, double value, DoubleConsumer set) {
        EditBox box = new EditBox(font, 0, 0, BOX_WIDTH, WIDGET_HEIGHT, label);
        box.setMaxLength(9);
        box.setValue(formatNumber(value));
        box.setFilter(typed -> typed.matches(allowed));
        String shown = box.getValue();
        savers.add(() -> {
            // The box can show less than the whole number. Don't cut ones nobody touched
            if (box.getValue().equals(shown)) return;
            try {
                set.accept(Double.parseDouble(box.getValue()));
            } catch (NumberFormatException ignored) {
                // An empty box or a lone dot keeps the old number
            }
        });
        rows.add(new Row(label, tip, box));
    }

    private static String formatNumber(double value) {
        if (value == Math.rint(value)) return String.valueOf((long) value);
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private void addToggle(String name, boolean value, Function<Boolean, Component> label, Consumer<Boolean> set) {
        boolean[] on = {value};
        Button button = Button.builder(label.apply(value), b -> {
            on[0] = !on[0];
            b.setMessage(label.apply(on[0]));
        }).size(BOX_WIDTH, WIDGET_HEIGHT).build();
        savers.add(() -> set.accept(on[0]));
        rows.add(new Row(text(name), text(name + ".tip"), button));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, TITLE_TOP, 0xFFFFFF);
        graphics.drawCenteredString(font, text("server").withStyle(ChatFormatting.GRAY), width / 2, SUBTITLE_TOP, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    private final class Row extends ContainerObjectSelectionList.Entry<Row> {
        private final Component label;
        private final Component tip;
        private final List<AbstractWidget> widgets;

        private Row(Component label, Component tip, AbstractWidget... widgets) {
            this.label = label;
            this.tip = tip;
            this.widgets = List.of(widgets);
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX, int mouseY,
                           boolean hovered, float partialTick) {
            graphics.drawString(font, label, left, top + 6, 0xFFFFFF);
            if (tip != CommonComponents.EMPTY && hovered && mouseX >= left && mouseX < left + font.width(label)) {
                setTooltipForNextRenderPass(font.split(tip, TIP_WIDTH));
            }
            for (AbstractWidget widget : widgets) {
                widget.setPosition(left + width - BOX_WIDTH, top + 1);
                widget.render(graphics, mouseX, mouseY, partialTick);
            }
        }

        @Override
        public List<? extends GuiEventListener> children() { return widgets; }

        @Override
        public List<? extends NarratableEntry> narratables() { return widgets; }
    }

    private final class Rows extends ContainerObjectSelectionList<Row> {
        private Rows(Minecraft minecraft, int width, int height, int top) {
            super(minecraft, width, height, top, ROW_HEIGHT);
        }

        private void add(Row row) {
            addEntry(row);
        }

        @Override
        public int getRowWidth() { return ROW_WIDTH; }

        @Override
        protected int getScrollbarPosition() {
            return width / 2 + ROW_WIDTH / 2 + 8;
        }
    }
}
