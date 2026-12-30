package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Set;
import net.minecraft.client.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class Firefly extends TextureSheetParticle {
    private static final int MAX_PER_TICK = 250;
    private static final double DENSITY = 3e-4;
    private static final int LIFE = 50;
    private static final float SIZE = 2.4f;
    private static final float GROW_FROM = 40;
    private static final int TOWER_TOP = 84;
    private static final double NEAR = 4;
    private static final float VIEW_MARGIN = 1.15f;
    private static final float[] DIM = {0.2f, 0.55f, 1f};
    private static final float[] BRIGHT = {0.4f, 0.85f, 1f};
    private static final Set<Block> GROUND = Set.of(Blocks.DARK_OAK_LEAVES, Blocks.BLACKSTONE, Blocks.OBSIDIAN);
    private static final ResourceLocation SPRITE = ResourceLocation.withDefaultNamespace("generic_0");
    private static float viewCos = -1;

    private Firefly(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y - 0.125, z, 0, rollSinkSpeed(level.random), 0);
        setSprite(sprite);
        setSize(0.001f, 0.001f);
        quadSize *= random.nextFloat() * 0.6f + 0.6f;
        hasPhysics = false;
        friction = 1;
        gravity = 0;
    }

    private static double rollSinkSpeed(RandomSource random) {
        return random.nextFloat() * -1.9 * random.nextFloat() * 0.1;
    }

    static void updateView(Matrix4f projection) {
        float x = projection.m00();
        float y = projection.m11();
        float tan = VIEW_MARGIN * (float) Math.sqrt(1 / (x * x) + 1 / (y * y));
        viewCos = (float) (1 / Math.sqrt(1 + tan * tan));
    }

    static void spawnAround(Minecraft mc, ClientLevel level, RandomSource random) {
        BlockPos.MutableBlockPos top = new BlockPos.MutableBlockPos();
        int range = mc.options.getEffectiveRenderDistance() * 16;
        int count = (int) Math.min(MAX_PER_TICK, DENSITY * 4.0 * range * range);
        TextureAtlas atlas = (TextureAtlas) mc.getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
        TextureAtlasSprite sprite = atlas.getSprite(SPRITE);
        for (int i = 0; i < count; i++) {
            int x = Mth.floor(mc.player.getX() + (random.nextDouble() * 2 - 1) * range);
            int z = Mth.floor(mc.player.getZ() + (random.nextDouble() * 2 - 1) * range);
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            top.set(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
            if (top.getY() >= TOWER_TOP || !GROUND.contains(level.getBlockState(top).getBlock())) continue;
            Firefly firefly = create(level, top, random, sprite);
            double far = Math.hypot(x - mc.player.getX(), z - mc.player.getZ()) / GROW_FROM;
            firefly.scale(SIZE * (float) Math.max(1, far));
            mc.particleEngine.add(firefly);
        }
    }

    private static Firefly create(ClientLevel level, BlockPos ground, RandomSource random, TextureAtlasSprite sprite) {
        double x = ground.getX() + random.nextDouble();
        double y = ground.getY() + 1.2 + random.nextDouble() * 2;
        double z = ground.getZ() + random.nextDouble();
        Firefly firefly = new Firefly(level, x, y, z, sprite);
        float t = random.nextFloat();
        firefly.setColor(Mth.lerp(t, DIM[0], BRIGHT[0]), Mth.lerp(t, DIM[1], BRIGHT[1]), Mth.lerp(t, DIM[2], BRIGHT[2]));
        firefly.setLifetime(LIFE + random.nextInt(LIFE * 3 / 5));
        return firefly;
    }

    // There can be thousands of them at once, so this skips moving a bounding box around like other particles do
    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age >= lifetime) {
            remove();
            return;
        }
        age++;
        x += xd;
        y += yd;
        z += zd;
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        Vec3 cam = camera.getPosition();
        Vector3f look = camera.getLookVector();
        double dx = x - cam.x;
        double dy = y - cam.y;
        double dz = z - cam.z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double ahead = dx * look.x() + dy * look.y() + dz * look.z();
        if (distance < NEAR || ahead >= viewCos * distance) super.render(buffer, camera, partialTick);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    @Override
    protected int getLightColor(float partialTick) {
        return LightTexture.FULL_BRIGHT;
    }
}
