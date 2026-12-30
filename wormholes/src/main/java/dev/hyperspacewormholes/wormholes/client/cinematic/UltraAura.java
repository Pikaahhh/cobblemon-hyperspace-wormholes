package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hyperspacewormholes.wormholes.client.AfterShaders;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class UltraAura {
    private record Body(List<Vec3> points, double size, long frame) {}

    private static final int SPARKS = 110;
    private static final int CUBE_STEP = 2;
    private static final int ANIMATION_STEPS = 7;
    private static final double RISE = 0.2;
    private static final double PIXEL_SIZE = 0.011;
    private static final float[][] COLOURS = {{1f, 0.97f, 0.72f}, {1f, 0.8f, 0.22f}, {0.93f, 0.52f, 0.1f}};
    private static final float[][] CORNERS = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}, {-1, 1}, {1, 1}, {1, -1}, {-1, -1}};
    private static final Map<Integer, Body> BODIES = new HashMap<>();
    private static final Set<Integer> POWERED_UP = new HashSet<>();

    static void tick() {
        POWERED_UP.removeIf(id -> !(Cutscene.findNecrozma(id) instanceof PokemonEntity necrozma) || !isUltra(necrozma));
        BODIES.keySet().removeIf(id -> !(Cutscene.findNecrozma(id) instanceof PokemonEntity necrozma) || !hasAura(necrozma));
    }

    static void setPowered(PokemonEntity necrozma, boolean powered) {
        if (powered) POWERED_UP.add(necrozma.getId());
        else POWERED_UP.remove(necrozma.getId());
    }

    private static boolean isUltra(PokemonEntity pokemon) {
        return pokemon.getEntityData().get(PokemonEntity.getASPECTS()).contains("ultra-fusion");
    }

    private static boolean hasAura(PokemonEntity pokemon) {
        if (!isUltra(pokemon) || pokemon.getOwner() != null || UltraBurstCinematic.isBoss(pokemon)) return false;
        NecrozmaSceneCinematic scene = NecrozmaSceneCinematic.SCENE;
        if (scene.isFor(pokemon)) return scene.hasAura();
        return POWERED_UP.contains(pokemon.getId()) || pokemon.isBattling();
    }

    static void trackBody(Entity entity, PosableModel model, PosableState state) {
        if (!(entity instanceof PokemonEntity pokemon) || !hasAura(pokemon)) return;
        List<Vec3> points = new ArrayList<>();
        Vec3 pos = entity.getPosition(state.getPartialTicks());
        Vector3f centre = new Vector3f();
        Vector3f lowest = new Vector3f(Float.MAX_VALUE);
        Vector3f highest = new Vector3f(-Float.MAX_VALUE);
        int[] count = {0};
        Fx.forEachCube(model, state, (pose, cube, isCore) -> {
            int index = count[0];
            count[0]++;
            if (index % CUBE_STEP != 0) return;
            float x = (cube.minX + cube.maxX) / 2;
            float y = (cube.minY + cube.maxY) / 2;
            float z = (cube.minZ + cube.maxZ) / 2;
            pose.transformPosition(x / 16, y / 16, z / 16, centre);
            lowest.min(centre);
            highest.max(centre);
            points.add(pos.add(centre.x, centre.y, centre.z));
        });
        if (points.isEmpty()) return;
        double size = Math.max(1, highest.y - lowest.y);
        BODIES.put(entity.getId(), new Body(points, size, entity.level().getGameTime()));
    }

    static void draw(RenderLevelStageEvent event, float partialTick) {
        if (BODIES.isEmpty()) return;
        long now = Minecraft.getInstance().level.getGameTime();
        double time = now + (double) partialTick;
        Vec3 cam = event.getCamera().getPosition();
        Quaternionf facing = event.getCamera().rotation();
        Vector3f right = facing.transform(new Vector3f(1, 0, 0));
        Vector3f up = facing.transform(new Vector3f(0, 1, 0));
        MultiBufferSource.BufferSource buffers = AfterShaders.getBuffers();
        VertexConsumer buffer = buffers.getBuffer(RenderType.debugQuads());
        BODIES.forEach((id, body) -> {
            if (now - body.frame <= 2) drawSparks(buffer, cam, right, up, body, id, time);
        });
        buffers.endBatch(RenderType.debugQuads());
    }

    private static void drawSparks(VertexConsumer buffer, Vec3 cam, Vector3f right, Vector3f up, Body body, int id, double time) {
        RandomSource random = RandomSource.create(id * 31L);
        double pixel = PIXEL_SIZE * body.size;
        for (int i = 0; i < SPARKS; i++) {
            Vec3 from = body.points.get(random.nextInt(body.points.size()));
            double lasts = 16 + random.nextInt(12);
            double phase = random.nextInt(32);
            int width = random.nextInt(3) == 0 ? 2 : 1;
            double dx = (random.nextInt(5) - 2) * pixel;
            double dz = (random.nextInt(5) - 2) * pixel;
            double rise = RISE * body.size * (0.6 + random.nextDouble() * 0.8);

            double cycle = (time + phase) / lasts;
            int round = (int) Math.floor(cycle);
            int step = (int) ((cycle - round) * ANIMATION_STEPS);
            boolean isFlickering = Math.floorMod(round * 7 + i * 13 + (int) (time / 3), 9) == 0;
            if (isFlickering) continue;

            dx += Math.floorMod(round * 5 + i, 3) * pixel - pixel;
            Vec3 pos = from.add(dx, rise * step / ANIMATION_STEPS, dz).subtract(cam);
            float[] colour = COLOURS[step * COLOURS.length / ANIMATION_STEPS];
            addSquare(buffer, pos, right, up, (float) (pixel * width * 0.5), colour);
        }
    }

    private static void addSquare(VertexConsumer buffer, Vec3 pos, Vector3f right, Vector3f up, float half, float[] colour) {
        for (float[] corner : CORNERS) {
            float x = (float) pos.x + (right.x * corner[0] + up.x * corner[1]) * half;
            float y = (float) pos.y + (right.y * corner[0] + up.y * corner[1]) * half;
            float z = (float) pos.z + (right.z * corner[0] + up.z * corner[1]) * half;
            buffer.addVertex(x, y, z).setColor(colour[0], colour[1], colour[2], 0.9f);
        }
    }
}
