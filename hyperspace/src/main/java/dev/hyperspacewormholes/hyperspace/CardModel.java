package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.client.gui.PokemonGuiUtilsKt;
import com.cobblemon.mod.common.client.gui.ProfileTransformType;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.RenderContext;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.VaryingModelRepository;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.Species;
import com.cobblemon.mod.common.util.math.QuaternionUtilsKt;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Draws a Pokemon on a map card (HyperspaceCard): Cobblemon's model in its profile pose and idle animation, measured once
 * from its cubes and scaled to fit a box. The depth is cleared before and after, so the card can't cut into it and
 * whatever is drawn next goes over it.
 * A silhouette uses the text render type with a copy of the texture that keeps only its alpha, so every face is one flat
 * colour and the see-through parts stay see-through. If the texture can't be read, the Pokemon is drawn black instead.
 */
public final class CardModel {
    /** The turn of Cobblemon's summary screen (ModelWidget) without its tilt, mirrored so the Pokemon looks left. */
    private static final float YAW = 35f;
    /** Cobblemon's GUI model scale and push back, from drawProfilePokemon with ProfileTransformType.NONE. */
    private static final float UNIT = 20f, PUSH = -4f;
    /** The block light passed to drawProfilePokemon. */
    private static final int LIGHT = 13;
    /** The most ticks the animation moves on in one draw. */
    private static final double MAX_STEP = 5;
    private static final Map<ResourceLocation, ResourceLocation> ALPHA_ONLY = new HashMap<>();

    private final Species species;
    private final ResourceLocation speciesId;
    private final Set<String> aspects;
    private final FloatingState state = new FloatingState();
    private @Nullable Bounds bounds;
    private boolean failed;
    /** System.nanoTime() of the last draw, 0 before the first. */
    private long lastFrame;

    private record Bounds(double minX, double maxX, double minY, double maxY) {}

    private CardModel(Species species, Set<String> aspects) {
        this.species = species;
        this.speciesId = species.getResourceIdentifier();
        this.aspects = aspects;
        state.setCurrentAspects(aspects);
    }

    /** The model for a species id ("cobblemon:alakazam") and aspects, or null if this client doesn't have the species. */
    public static @Nullable CardModel of(String id, Collection<String> aspects) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        Species species = key == null ? null : PokemonSpecies.getByIdentifier(key);
        return species == null ? null : new CardModel(species, new HashSet<>(aspects));
    }

    /**
     * Draws it standing on feetY, centred on cx and as big as fits in maxW x maxH (card pixels). flat is the ARGB colour of
     * a silhouette, or 0 for its own colours.
     */
    public void draw(GuiGraphics graphics, float cx, float feetY, float maxW, float maxH, int flat) {
        if (failed) return;
        Bounds b = bounds();
        if (b == null) return;
        // FloatingState adds up the ticks it's given, so this has to be the time since the last frame, not a partial tick
        long now = System.nanoTime();
        float step = lastFrame == 0 ? 0f : (float) Mth.clamp((now - lastFrame) / 1e9 * 20, 0, MAX_STEP);
        lastFrame = now;
        float scale = (float) Math.min(maxW / (b.maxX() - b.minX()), maxH / (b.maxY() - b.minY()));
        PoseStack poses = graphics.pose();
        graphics.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        poses.pushPose();
        try {
            poses.translate(cx - (b.minX() + b.maxX()) / 2 * scale, feetY - b.maxY() * scale, 0);
            // z keeps Cobblemon's own GUI depth, or the model z-fights
            poses.scale(scale, scale, 1f);
            state.setCurrentAspects(aspects);
            if (flat == 0) drawProfile(poses, step, 1f);
            else drawSilhouette(poses, step, flat);
        } catch (RuntimeException e) {
            failed = true;
            if (state.getCurrentModel() != null) state.getCurrentModel().setDefault();
            Hyperspace.LOGGER.warn("Couldn't draw the {} model on a map card", speciesId, e);
        } finally {
            poses.popPose();
            Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
            Lighting.setupFor3DItems();
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        }
    }

    private void drawProfile(PoseStack poses, float step, float shade) {
        PokemonGuiUtilsKt.drawProfilePokemon(speciesId, poses, turn(), PoseType.PROFILE, state, step, UNIT,
                ProfileTransformType.NONE, false, false, shade, shade, shade, 1f, 0f, 0f, LIGHT);
    }

    private void drawSilhouette(PoseStack poses, float step, int colour) {
        ResourceLocation texture = alphaOnly(VaryingModelRepository.INSTANCE.getTexture(speciesId, state));
        if (texture == null) {
            drawProfile(poses, step, 0f);
            return;
        }
        place(poses);
        PosableModel model = posed(step);
        MultiBufferSource.BufferSource buffer = Minecraft.getInstance().renderBuffers().bufferSource();
        model.render(model.getContext(), poses, buffer.getBuffer(RenderType.text(texture)), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, colour);
        buffer.endBatch();
        model.setDefault();
    }

    private static Quaternionf turn() {
        return QuaternionUtilsKt.fromEulerXYZDegrees(new Quaternionf(), new Vector3f(0f, YAW, 0f));
    }

    /** The same transform as drawProfilePokemon: the scale with z flipped, the push back, then the turn. */
    private static void place(PoseStack poses) {
        poses.scale(UNIT, UNIT, -UNIT);
        poses.translate(0f, 0f, PUSH);
        poses.mulPose(turn());
    }

    /** Poses the model in its profile pose, with the render context filled the way drawProfilePokemon does it. */
    private PosableModel posed(float partialTick) {
        state.setCurrentAspects(aspects);
        PosableModel model = VaryingModelRepository.INSTANCE.getPoser(speciesId, state);
        RenderContext context = new RenderContext();
        model.setContext(context);
        context.put(RenderContext.Companion.getTEXTURE(), VaryingModelRepository.INSTANCE.getTextureNoSubstitute(speciesId, state));
        context.put(RenderContext.Companion.getSCALE(), species.getForm(aspects).getBaseScale());
        context.put(RenderContext.Companion.getSPECIES(), speciesId);
        context.put(RenderContext.Companion.getASPECTS(), aspects);
        context.put(RenderContext.Companion.getRENDER_STATE(), RenderContext.RenderState.PROFILE);
        context.put(RenderContext.Companion.getPOSABLE_STATE(), state);
        context.put(RenderContext.Companion.getDO_QUIRKS(), false);
        state.setCurrentModel(model);
        state.setPoseToFirstSuitable(PoseType.PROFILE);
        state.updatePartialTicks(partialTick);
        model.applyAnimations(null, state, 0f, 0f, 0f, 0f, 0f);
        return model;
    }

    /** The size of the resting profile pose before draw scales it, or null if it can't be measured. */
    private @Nullable Bounds bounds() {
        if (bounds == null && !failed) {
            bounds = measure();
            failed = bounds == null;
        }
        return bounds;
    }

    private @Nullable Bounds measure() {
        PosableModel model = null;
        try {
            model = posed(0f);
            if (!((Object) model.getRootPart() instanceof ModelPart root)) {
                Hyperspace.LOGGER.warn("The {} model has no root part to measure", speciesId);
                return null;
            }
            PoseStack stack = new PoseStack();
            place(stack);
            double[] min = {Double.MAX_VALUE, Double.MAX_VALUE}, max = {-Double.MAX_VALUE, -Double.MAX_VALUE};
            // every cube's corners through its part's pose; cubes are in model pixels, sixteen to a unit
            Vector3f corner = new Vector3f();
            root.visit(stack, (pose, path, index, cube) -> {
                for (float x : new float[]{cube.minX, cube.maxX}) {
                    for (float y : new float[]{cube.minY, cube.maxY}) {
                        for (float z : new float[]{cube.minZ, cube.maxZ}) {
                            pose.pose().transformPosition(x / 16f, y / 16f, z / 16f, corner);
                            min[0] = Math.min(min[0], corner.x());
                            max[0] = Math.max(max[0], corner.x());
                            min[1] = Math.min(min[1], corner.y());
                            max[1] = Math.max(max[1], corner.y());
                        }
                    }
                }
            });
            return max[0] > min[0] && max[1] > min[1] ? new Bounds(min[0], max[0], min[1], max[1]) : null;
        } catch (RuntimeException e) {
            Hyperspace.LOGGER.warn("Couldn't measure the {} model", speciesId, e);
            return null;
        } finally {
            if (model != null) model.setDefault();
        }
    }

    /** A white copy of a texture that keeps only its alpha, made once, or null if the texture can't be read. */
    private static @Nullable ResourceLocation alphaOnly(ResourceLocation texture) {
        if (ALPHA_ONLY.containsKey(texture)) return ALPHA_ONLY.get(texture);
        ResourceLocation copy = null;
        Minecraft mc = Minecraft.getInstance();
        try {
            Optional<Resource> resource = mc.getResourceManager().getResource(texture);
            if (resource.isPresent()) {
                try (InputStream in = resource.get().open()) {
                    NativeImage image = NativeImage.read(in);
                    for (int y = 0; y < image.getHeight(); y++) {
                        for (int x = 0; x < image.getWidth(); x++) image.setPixelRGBA(x, y, image.getPixelRGBA(x, y) | 0x00FFFFFF);
                    }
                    copy = Hyperspace.id("map_silhouette/" + texture.getNamespace() + "/" + texture.getPath());
                    mc.getTextureManager().register(copy, new DynamicTexture(image));
                }
            }
        } catch (IOException e) {
            Hyperspace.LOGGER.warn("Couldn't read {} for a map silhouette: {}", texture, e.toString());
            copy = null;
        }
        ALPHA_ONLY.put(texture, copy);
        return copy;
    }
}
