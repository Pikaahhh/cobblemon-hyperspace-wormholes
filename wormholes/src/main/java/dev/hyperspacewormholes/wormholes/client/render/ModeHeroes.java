package dev.hyperspacewormholes.wormholes.client.render;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.client.gui.*;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.Species;
import com.cobblemon.mod.common.util.math.QuaternionUtilsKt;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.ride.WormholeType;
import dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

// The Pokemon on the mode screen. Models come in any size from resource packs, so they get measured and scaled to fit
final class ModeHeroes {
    private record Hero(String species, Set<String> aspects, PoseType pose, float z, float[] tint, float yaw, float swayPhase,
                        float bob, float bobPhase) {
        float getYaw(float time) {
            return yaw + SWAY * ModeStage.getWave(time, 1, swayPhase);
        }

        float getBob(float time, float screenHeight) {
            return screenHeight * bob * ModeStage.getWave(time, 2, bobPhase);
        }
    }

    // Where Latias or Latios goes in the box they're both in, as shares of it
    private record Spot(float x, float y, float width, float height, float follow, float breathPhase) {}
    private record Box(float left, float top, float width, float height) {}
    private record Edges(float left, float top, float right, float bottom) {
        static Edges around(Box a, Box b) {
            return new Edges(Math.min(a.left, b.left), Math.min(a.top, b.top),
                    Math.max(a.left + a.width, b.left + b.width), Math.max(a.top + a.height, b.top + b.height));
        }
    }

    private record Placement(float x, float y, float scale, float depth) {}

    private static final float[] COOL = {0.9f, 0.96f, 1f};
    private static final float[] WARM = {1f, 0.95f, 0.86f};
    private static final Hero LATIAS = new Hero("latias", Set.of(), PoseType.FLY, 0, COOL, 312, 0.8f, 0.008f, 1.3f);
    private static final Hero LATIOS = new Hero("latios", Set.of(), PoseType.FLY, 70, COOL, 316, 0, 0.008f, 2.2f);
    private static final Hero NECROZMA = new Hero(
            "necrozma", Set.of("ultra-fusion"), PoseType.PROFILE, 80, WARM, -36.6f + 15, 1.6f, 0.006f, 2.1f);
    private static final float SHINY_CHANCE = 0.2f;
    private static final float PITCH = -6;
    private static final float SWAY = 2.5f;
    private static final float BREATH = 0.012f;
    private static final float PROFILE_SCALE = 20;
    private static final float GUESSED_HEIGHT = 33;

    private static final Spot LATIAS_SPOT = new Spot(0.38f, 0.33f, 0.6f, 0.6f, 0.8f, 0);
    private static final Spot LATIOS_SPOT = new Spot(0.64f, 0.67f, 0.64f, 0.6f, 1, 0.9f);
    private static final float PAIR_WIDTH = 0.45f;
    private static final float PAIR_HEIGHT = 0.6f;
    private static final float PAIR_GROWTH = 1.18f;
    private static final float PAIR_BELOW = 0.45f;
    private static final float WORMHOLE_Z = -300;

    private static final float FEET_BELOW = 6;
    private static final double BALL_AGE = 12 * 20;
    private static final float BALL_GLOW = 1.3f;
    private static final float MOUTH_TIP = 1.8f;

    private final ModeStage stage;
    private final Map<Hero, FloatingState> states = new HashMap<>();
    private final Set<Hero> unmeasured = new HashSet<>();
    private @Nullable LightBall ball;
    private ModeSide side;
    private GuiGraphics g;
    private float time;

    ModeHeroes(ModeStage stage) {
        this.stage = stage;
    }

    void draw(GuiGraphics g, float time) {
        this.g = g;
        this.time = time;
        startSide(stage.standard);
        drawStandard();
        finishSide();
        startSide(stage.progression);
        drawProgression();
        finishSide();
    }

    private void startSide(ModeSide side) {
        this.side = side;
        side.maskOtherSide();
    }

    private void finishSide() {
        g.flush();
        ModeStage.clearDepth();
    }

    private float getArtBottom() {
        return Math.min(stage.height, Math.max(stage.artBottom, stage.artTop + 20));
    }

    private float getShiftX() {
        return -stage.lookX * 4;
    }

    private float getShiftY() {
        return -stage.lookY * 3;
    }

    private @Nullable ModelBounds getBounds(Hero hero) {
        return ModePoses.getBounds(states.get(hero));
    }

    private void drawStandard() {
        ModelBounds latias = getBounds(LATIAS);
        ModelBounds latios = getBounds(LATIOS);
        Box box;
        if (latias != null && latios != null) box = getPairBox(latias, latios);
        else box = getGuessedBox();
        drawWormhole(box);

        drawPairHero(LATIAS, LATIAS_SPOT, box);
        drawPairHero(LATIOS, LATIOS_SPOT, box);
    }

    private Box getPairBox(ModelBounds latias, ModelBounds latios) {
        float width = stage.width * PAIR_WIDTH * PAIR_GROWTH;
        float height = stage.height * PAIR_HEIGHT * PAIR_GROWTH;
        Edges pair = Edges.around(fitInSpot(latias, LATIAS_SPOT, width, height), fitInSpot(latios, LATIOS_SPOT, width, height));

        int bandTop = ModeStage.getBandTop(stage.height);
        float ceiling = stage.artTop + 3;
        float floor = bandTop + (stage.bandEnd - bandTop) * PAIR_BELOW;
        int bolt = ModeBolt.getLeftmost(stage.width, stage.height, 0, Math.round(ceiling), Math.round(floor));
        float fit = Math.min((floor - ceiling) / (pair.bottom - pair.top), (bolt - 8) / (pair.right - pair.left));
        float left = bolt / 2f - fit * (pair.left + pair.right) / 2f;
        return new Box(left, floor - fit * pair.bottom, width * fit, height * fit);
    }

    private static Box fitInSpot(ModelBounds bounds, Spot spot, float boxWidth, float boxHeight) {
        float width = bounds.getWidth() * PROFILE_SCALE;
        float height = bounds.getHeight() * PROFILE_SCALE;
        float fit = Math.min(boxWidth * spot.width / width, boxHeight * spot.height / height);
        float left = boxWidth * spot.x - fit * width / 2;
        float top = boxHeight * spot.y - fit * height / 2;
        return new Box(left, top, fit * width, fit * height);
    }

    private Box getGuessedBox() {
        float top = stage.artTop;
        float bottom = getArtBottom();
        float width = Math.min(stage.width * PAIR_WIDTH * PAIR_GROWTH, stage.width / 2f - 10);
        float height = Math.min(stage.height * PAIR_HEIGHT * PAIR_GROWTH, bottom - top - 6);
        return new Box(stage.width * 0.25f - width / 2f, (top + bottom) / 2f - height / 2f, width, height);
    }

    private void drawWormhole(Box box) {
        float artHeight = getArtBottom() - stage.artTop;
        float height = Math.min(stage.height * PAIR_HEIGHT, artHeight - 10);
        float radius = Math.min(height * 0.24f, stage.width * PAIR_WIDTH * 0.16f);
        float x = Math.max(radius * 1.1f, box.left + box.width * 0.12f) + getShiftX() * 0.6f;
        float middle = box.top + box.height * (LATIAS_SPOT.y + LATIOS_SPOT.y) / 2;
        float y = middle + artHeight * 0.09f + getShiftY() * 0.6f;
        Quaternionf facing = new Quaternionf().rotateY(30 * Mth.DEG_TO_RAD).rotateX(-6 * Mth.DEG_TO_RAD);

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, WORMHOLE_Z);
        pose.scale(radius, -radius, radius);
        WormholeVisual.draw(g.bufferSource(), pose.last().pose(), facing, new Quaternionf(), time * 20, 1f, 0,
                WormholeType.WATER, false, 1f);
        g.flush();
        float ringAlpha = 0.82f + 0.18f * ModeStage.getWave(time, 3, 0);
        WormholeVisual.drawRings(g.bufferSource(), pose.last().pose(), facing, 1f, 3, ringAlpha);
        g.flush();
        pose.popPose();
    }

    private void drawPairHero(Hero hero, Spot spot, Box box) {
        float breath = 1 + BREATH * ModeStage.getWave(time, 2, spot.breathPhase);
        float x = box.left + box.width * spot.x + getShiftX() * spot.follow;
        float y = box.top + box.height * spot.y + getShiftY() * spot.follow + hero.getBob(time, stage.height);
        float width = box.width * spot.width * breath;
        float height = box.height * spot.height * breath;
        drawHero(hero, x, y, width, height);
    }

    private void drawProgression() {
        ball = null;
        float x = stage.width * 0.75f + 4 + getShiftX();
        float feet = stage.bandEnd + FEET_BELOW + getShiftY() + NECROZMA.getBob(time, stage.height);
        drawHero(NECROZMA, x, feet, stage.width / 2f, getArtBottom() - stage.artTop);
        if (ball != null) ball.draw(stage.quads.pose, time);
    }

    private void drawHero(Hero hero, float x, float y, float boxWidth, float boxHeight) {
        // Give each one its own depth or they cut into each other
        g.flush();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        buffers.endBatch();
        ModeStage.clearDepth();
        side.maskOtherSide();

        Species species = PokemonSpecies.getByName(hero.species);
        if (species == null || !species.getImplemented() || boxWidth < 4 || boxHeight < 4) return;
        FloatingState state = states.computeIfAbsent(hero, ModeHeroes::createState);
        Quaternionf rotation = QuaternionUtilsKt.fromEulerXYZDegrees(new Quaternionf(), new Vector3f(PITCH, hero.getYaw(time), 0));
        ModePoses.startPosing(state, hero.species, time, rotation);
        if (getBounds(hero) == null) measure(hero, species, state, rotation);
        Placement placement = placeHero(hero, x, y, boxWidth, boxHeight);
        drawPokemon(hero, species, state, rotation, placement, stage.frameTicks, hero.tint);
        ModePoses.stopPosing();
    }

    // ModePoses measures whatever gets drawn, so this draws it once where nobody can see it
    private void measure(Hero hero, Species species, FloatingState state, Quaternionf rotation) {
        g.enableScissor(0, 0, 0, 0);
        drawPokemon(hero, species, state, rotation, new Placement(0, 0, 1, 1), 0, Draw.WHITE);
        Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
        g.disableScissor();
    }

    private static FloatingState createState(Hero hero) {
        FloatingState state = new FloatingState();
        Set<String> aspects = new HashSet<>(hero.aspects);
        if (Math.random() < SHINY_CHANCE) aspects.add("shiny");
        state.setCurrentAspects(aspects);
        return state;
    }

    private void drawPokemon(Hero hero, Species species, FloatingState state, Quaternionf rotation, Placement placement,
                             float ticks, float[] tint) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(placement.x, placement.y, hero.z);
        pose.scale(placement.scale, placement.scale, placement.depth);
        PokemonGuiUtilsKt.drawProfilePokemon(species.getResourceIdentifier(), pose, new Quaternionf(rotation), hero.pose,
                state, ticks, PROFILE_SCALE, ProfileTransformType.SUMMARY, false, true, tint[0], tint[1], tint[2], 1f, 0f, 0f, 15);
        pose.popPose();
    }

    private Placement placeHero(Hero hero, float x, float y, float boxWidth, float boxHeight) {
        ModelBounds bounds = getBounds(hero);
        if (bounds != null) {
            if (hero == NECROZMA) return placeNecrozma(bounds, x, y, boxHeight);
            return placeInMiddle(bounds, x, y, boxWidth, boxHeight);
        }

        if (unmeasured.add(hero)) {
            Wormholes.LOGGER.warn("Mode screen: {} could not be measured; drawn at a guessed size", hero.species);
        }
        float size = Math.min(boxWidth, boxHeight) * 0.6f;
        float scale = size / GUESSED_HEIGHT;
        return new Placement(x, y - size / 2f - 5 * scale, scale, scale * 0.1f);
    }

    private static Placement placeInMiddle(ModelBounds bounds, float x, float y, float boxWidth, float boxHeight) {
        float fitWidth = boxWidth / (PROFILE_SCALE * bounds.getWidth());
        float fitHeight = boxHeight / (PROFILE_SCALE * bounds.getHeight());
        float scale = Math.min(fitWidth, fitHeight);
        float left = x - scale * PROFILE_SCALE * bounds.getMiddleX();
        float top = y - scale * PROFILE_SCALE * bounds.getMiddleY();
        return new Placement(left, top, scale, scale * bounds.scale * bounds.scale);
    }

    private static Placement standAt(ModelBounds bounds, float x, float feet, float scale) {
        float left = x - scale * PROFILE_SCALE * bounds.getMiddleX();
        float top = feet - scale * PROFILE_SCALE * bounds.bottom;
        return new Placement(left, top, scale, scale * bounds.scale * bounds.scale);
    }

    // The ball has to fit too. It's above Necrozma and shoves them both over if it would touch the bolt
    private Placement placeNecrozma(ModelBounds bounds, float x, float feet, float artHeight) {
        if (Float.isNaN(bounds.headX) || Float.isNaN(bounds.jawX)) {
            float scale = artHeight * 1.3f / (PROFILE_SCALE * bounds.getHeight());
            return standAt(bounds, x, feet, scale);
        }

        float radius = (float) BurnsSkyTimeline.getBallRadius(BALL_AGE) * bounds.scale;
        Vector2f middle = getBallMiddle(bounds);
        float glow = LightBall.getOuterRadius(radius) * BALL_GLOW;
        float top = Math.min(bounds.top, middle.y - glow);
        float scale = (feet - (stage.artTop + 6)) / (PROFILE_SCALE * (bounds.bottom - top));
        Placement placement = standAt(bounds, x, feet, scale);
        float ballX = placement.x + scale * PROFILE_SCALE * middle.x;
        float ballY = placement.y + scale * PROFILE_SCALE * middle.y;

        float shove = getShoveFromEdges(ballX, ballY, scale * PROFILE_SCALE * glow);
        ball = new LightBall(ballX + shove, ballY, scale * PROFILE_SCALE * radius);
        return new Placement(placement.x + shove, placement.y, scale, placement.depth);
    }

    private static Vector2f getBallMiddle(ModelBounds bounds) {
        double angle = BurnsSkyTimeline.HOLD_ANGLE;
        double outer = BurnsSkyTimeline.getBallRadius(BALL_AGE) * BurnsSkyTimeline.BALL_OUTER;
        double reach = outer * (Math.sin(angle) + Math.sqrt(2) * Math.cos(angle)) + BurnsSkyTimeline.HEAD_GAP;
        float distance = (float) (reach * BurnsSkyTimeline.getMouthDistance(BALL_AGE)) * bounds.scale;
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float mouthX = bounds.jawX + MOUTH_TIP * (bounds.jawX - bounds.headX);
        float mouthY = bounds.jawY + MOUTH_TIP * (bounds.jawY - bounds.headY);
        return new Vector2f(mouthX + (bounds.facing.x * cos + bounds.up.x * sin) * distance,
                mouthY + (bounds.facing.y * cos + bounds.up.y * sin) * distance);
    }

    private float getShoveFromEdges(float x, float y, float glow) {
        float push = -ModeBolt.getMaxPush(stage.width);
        int top = Math.round(y - glow);
        int bottom = Math.round(y + glow);
        int bolt = ModeBolt.getRightmost(stage.width, stage.height, push, top, bottom);
        float fromBolt = Math.max(0, bolt + ModeBolt.MARGIN + 2 - (x - glow));
        if (fromBolt > 0) return fromBolt;
        return Math.min(0, stage.width - 2 - (x + glow));
    }
}
