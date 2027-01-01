package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.api.pokedex.PokedexEntryProgress;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.pokemon.status.Statuses;
import com.cobblemon.mod.common.client.battle.*;
import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.gui.battle.BattleOverlay;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.pokemon.Species;
import com.cobblemon.mod.common.pokemon.status.PersistentStatus;
import dev.hyperspacewormholes.wormholes.network.BossAlliesPayload;
import dev.hyperspacewormholes.wormholes.network.BossAlliesPayload.Ally;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;

public final class BossAlliesHud {
    private static final float SCALE = 0.75f;
    private static final float TILE_HEIGHT = BattleOverlay.COMPACT_TILE_HEIGHT * SCALE;
    private static final int GAP = 2;
    private static final int NAME_LEFT = 7;
    private static final int NAME_HEIGHT = 7;
    private static final float NAME_SCALE = 0.7f;
    private static final float MIN_ALPHA = 0.05f;

    // Battle Extras has stat bars under your own tile and a row of Pokemon down the side
    private static final boolean HAS_BATTLE_EXTRAS = FabricLoader.getInstance().isModLoaded("cobblemon-battle-extras");
    private static final int LEFT = HAS_BATTLE_EXTRAS ? 28 : BattleOverlay.HORIZONTAL_INSET;
    private static final int STAT_BARS_HEIGHT = HAS_BATTLE_EXTRAS ? 11 : 0;

    private static List<Row> rows = List.of();
    private static boolean isDrawing;

    private static final class Row {
        final FloatingState state = new FloatingState();
        Ally ally;
        float displayedHp;
    }

    public static void register() {
        WormholesClient.onDisconnect(() -> rows = List.of());
    }

    public static void receive(BossAlliesPayload payload) {
        rows = payload.allies().stream().map(BossAlliesHud::createRow).toList();
    }

    private static Row createRow(Ally ally) {
        Row row = rows.stream().filter(old -> isSamePokemon(old.ally, ally)).findFirst().orElseGet(Row::new);
        if (row.ally == null) row.displayedHp = ally.hp();
        row.ally = ally;
        row.state.setCurrentAspects(ally.aspects());
        return row;
    }

    private static boolean isSamePokemon(Ally old, Ally ally) {
        return old.player().equals(ally.player()) && old.species().equals(ally.species()) && old.name().equals(ally.name());
    }

    public static boolean isDrawing() {
        return isDrawing;
    }

    public static void draw(GuiGraphics g, DeltaTracker delta) {
        ClientBattle battle = CobblemonClient.INSTANCE.getBattle();
        if (battle == null || rows.isEmpty() || BossHud.isUiHidden()) return;
        ClientBattleActor own = battle.getParticipatingActor(Minecraft.getInstance().player.getUUID());
        float alpha = (float) CobblemonClient.INSTANCE.getBattleOverlay().getOpacity();
        if (own == null || alpha < MIN_ALPHA) return;

        float dt = Minecraft.getInstance().isPaused() ? 0f : delta.getRealtimeDeltaTicks() / 20f;
        int ownTiles = Math.max(1, own.getActivePokemon().size());
        float y = BattleOverlay.VERTICAL_INSET + ownTiles * BattleOverlay.VERTICAL_SPACING + STAT_BARS_HEIGHT + GAP;
        for (Row row : rows) {
            row.displayedHp = BossHud.easeHp(row.displayedHp, row.ally.hp(), dt);
            Species species = PokemonSpecies.INSTANCE.getByIdentifier(row.ally.species());
            if (species == null) continue;
            drawPlayerName(g, row.ally.playerName(), y, alpha);
            drawTile(g, delta, row, species, y + NAME_HEIGHT, alpha);
            y += NAME_HEIGHT + TILE_HEIGHT + GAP;
        }
    }

    private static void drawPlayerName(GuiGraphics g, String name, float y, float alpha) {
        g.pose().pushPose();
        g.pose().translate(LEFT + NAME_LEFT, y, 0f);
        g.pose().scale(NAME_SCALE, NAME_SCALE, 1f);
        g.drawString(Minecraft.getInstance().font, name, 0, 0, Math.round(alpha * 255f) << 24 | 0xFFFFFF, true);
        g.pose().popPose();
    }

    private static void drawTile(GuiGraphics g, DeltaTracker delta, Row row, Species species, float y, float alpha) {
        Ally ally = row.ally;
        PersistentStatus status = Statuses.getStatus(ally.status()) instanceof PersistentStatus persistent ? persistent : null;
        g.pose().pushPose();
        g.pose().translate(LEFT, y, 0f);
        g.pose().scale(SCALE, SCALE, 1f);
        isDrawing = true;
        CobblemonClient.INSTANCE.getBattleOverlay().drawBattleTile(g, 0f, 0f, delta.getGameTimeDeltaPartialTick(false), false, species,
                ally.level(), ally.name().copy(), ally.gender(), status, row.state, null, alpha, null, 1, row.displayedHp, false, false,
                true, null, false, PokedexEntryProgress.UNREGISTERED);
        isDrawing = false;
        g.pose().popPose();
    }
}
