package dev.hyperspacewormholes.wormholes.client.battlecamera;

import static dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline.*;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.FormData;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;

final class ArenaStage {
    private static final double RADIUS = 14, WIDE_RADIUS = 24;
    private static final double WIDE_ACROSS = 13, WIDE_HIGH = 15;
    private static final double WIDE_BEHIND = 10, WIDE_AHEAD = 19;
    private static final double WINGSPAN = 2.4;
    private static final double BODY_DEPTH = 0.35;
    private static final double MOUTH_HEIGHT = 0.85;
    private static final double HELD_RADIUS = HELD_SCALE * BALL_RADIUS * BALL_OUTER;

    final Vec3 bossPos;
    final Vec3 trainerDir;
    final List<AABB> mainBoxes = new ArrayList<>();
    private final boolean isWide;

    ArenaStage(Minecraft mc, List<Entity> bosses, Collection<Entity> allies, Vec3 bossPos, boolean isWide) {
        this.bossPos = bossPos;
        this.isWide = isWide;
        trainerDir = findTrainerDir(mc, bosses, allies);
        if (isWide) addWholeArena();
        else addEveryone(mc, bosses, allies);
    }

    static boolean isNecrozma(Entity boss) {
        return boss instanceof PokemonEntity pokemon
                && pokemon.getPokemon().getSpecies().getResourceIdentifier().getPath().equals("necrozma");
    }

    // Around Necrozma it's always straight along x or z because its box can't turn
    private Vec3 findTrainerDir(Minecraft mc, List<Entity> bosses, Collection<Entity> allies) {
        Vec3 direction = Vec3.ZERO;
        for (Entity entity : allies) direction = direction.add(entity.position().subtract(bossPos));
        for (Entity entity : mc.level.entitiesForRendering()) {
            boolean ally = entity instanceof Player || isOwned(entity);
            if (ally && !bosses.contains(entity) && !allies.contains(entity) && contains(entity)) {
                direction = direction.add(entity.position().subtract(bossPos));
            }
        }
        if (direction.horizontalDistanceSqr() < 1e-4) direction = mc.player.position().subtract(bossPos);
        if (isWide && direction.horizontalDistanceSqr() >= 1e-4) return new Vec3(direction.x, 0, direction.z).normalize();
        if (Math.abs(direction.x) > Math.abs(direction.z)) return new Vec3(Math.signum(direction.x), 0, 0);
        return new Vec3(0, 0, direction.z == 0 ? -1 : Math.signum(direction.z));
    }

    private static boolean isOwned(Entity entity) {
        return entity instanceof PokemonEntity pokemon && pokemon.getOwnerUUID() != null;
    }

    boolean contains(Entity entity) {
        return entity.position().subtract(bossPos).horizontalDistance() < (isWide ? WIDE_RADIUS : RADIUS);
    }

    private void addWholeArena() {
        Vec3 across = new Vec3(-trainerDir.z, 0, trainerDir.x).scale(WIDE_ACROSS);
        mainBoxes.add(new AABB(bossPos.subtract(across).subtract(trainerDir.scale(WIDE_BEHIND)),
                bossPos.add(across).add(trainerDir.scale(WIDE_AHEAD)).add(0, WIDE_HIGH, 0)));
    }

    private void addEveryone(Minecraft mc, List<Entity> bosses, Collection<Entity> allies) {
        for (Entity entity : bosses) mainBoxes.add(getDrawnBox(entity, entity.position()));
        for (Entity entity : allies) {
            if (contains(entity)) mainBoxes.add(entity.getBoundingBox());
        }
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!isOwned(entity) || bosses.contains(entity) || !contains(entity)) continue;
            if (entity.position().subtract(bossPos).dot(trainerDir) > 1) mainBoxes.add(entity.getBoundingBox());
        }
    }

    AABB getDrawnBox(Entity boss, Vec3 pos) {
        double height = boss.getBbHeight();
        double width = boss.getBbWidth();
        if (boss instanceof PokemonEntity pokemon) {
            FormData own = pokemon.getExposedForm();
            boolean hasSize = own.getHitbox().height() > 0 && own.getBaseScale() > 0;
            for (FormData form : pokemon.getPokemon().getSpecies().getForms()) {
                if (!hasSize || !form.getAspects().contains("ultra-fusion")) continue;
                double scale = boss.getBbHeight() / (own.getHitbox().height() * own.getBaseScale());
                height = Math.max(height, form.getHitbox().height() * form.getBaseScale() * scale);
                width = Math.max(width, form.getHitbox().width() * form.getBaseScale() * scale);
            }
        }

        double across = width / 2;
        double deep = width / 2;
        if (isNecrozma(boss)) {
            across = Math.max(width, height * WINGSPAN) / 2;
            deep = Math.max(width / 2, height * BODY_DEPTH);
        }
        double sizeX = trainerDir.x != 0 ? deep : across;
        double sizeZ = trainerDir.x != 0 ? across : deep;
        return new AABB(pos.x - sizeX, pos.y, pos.z - sizeZ, pos.x + sizeX, pos.y + height, pos.z + sizeZ);
    }

    List<AABB> getFlightBoxes(Entity boss) {
        AABB home = getDrawnBox(boss, bossPos);
        AABB risen = home.move(trainerDir.scale(-RETREAT_BACK).add(0, home.getYsize() * RISE_BODIES, 0));
        List<AABB> boxes = new ArrayList<>(List.of(home, risen));
        double reach = HEAD_GAP + HELD_RADIUS;
        for (AABB body : List.of(home, risen)) {
            Vec3 mouth = new Vec3(body.getCenter().x, body.minY + body.getYsize() * MOUTH_HEIGHT, body.getCenter().z);
            Vec3 centre = mouth.add(trainerDir.scale(Math.cos(HOLD_ANGLE) * reach)).add(0, Math.sin(HOLD_ANGLE) * reach, 0);
            boxes.add(new AABB(centre, centre).inflate(HELD_RADIUS));
        }
        return boxes;
    }
}
