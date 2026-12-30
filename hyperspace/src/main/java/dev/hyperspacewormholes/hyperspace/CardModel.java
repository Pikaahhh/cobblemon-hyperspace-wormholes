package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.client.gui.*;
import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.*;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.Species;
import com.cobblemon.mod.common.util.math.QuaternionUtilsKt;
import com.mojang.blaze3d.platform.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

public final class CardModel {
    private static final Quaternionf ROTATION =
            QuaternionUtilsKt.fromEulerXYZDegrees(new Quaternionf(), new Vector3f(0f, 35f, 0f));
    private static final float MODEL_SCALE = 20f;
    private static final Map<ResourceLocation, ResourceLocation> silhouetteTextures = new HashMap<>();

    private final Species species;
    private final ResourceLocation speciesId;
    private final Set<String> aspects;
    private final FloatingState state = new FloatingState();
    private Bounds bounds;
    private boolean failed;
    private long lastFrame;

    private record Bounds(double minX, double maxX, double minY, double maxY) {}

    private CardModel(Species species, Set<String> aspects) {
        this.species = species;
        this.speciesId = species.getResourceIdentifier();
        this.aspects = aspects;
    }

    public static @Nullable CardModel of(String id, Collection<String> aspects) {
        Species species = PokemonSpecies.getByIdentifier(ResourceLocation.parse(id));
        if (species == null) return null;
        return new CardModel(species, new HashSet<>(aspects));
    }

    public void draw(GuiGraphics graphics, float centreX, float feetY, float maxWidth, float maxHeight, int silhouetteColour) {
        if (bounds == null && !failed) measureBounds();
        if (failed) return;
        float partialTicks = getTicksSinceLastFrame();
        float scale = (float) Math.min(maxWidth / (bounds.maxX - bounds.minX), maxHeight / (bounds.maxY - bounds.minY));
        PoseStack poses = graphics.pose();

        // Clearing the depth keeps the model from cutting into the card or whatever's drawn after it
        graphics.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        poses.pushPose();
        try {
            poses.translate(centreX - (bounds.minX + bounds.maxX) / 2 * scale, feetY - bounds.maxY * scale, 0);
            poses.scale(scale, scale, 1f);
            state.setCurrentAspects(aspects);
            if (silhouetteColour == 0) {
                drawProfile(poses, partialTicks, 1f);
            } else {
                drawSilhouette(poses, partialTicks, silhouetteColour);
            }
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

    private float getTicksSinceLastFrame() {
        long now = System.nanoTime();
        long previous = lastFrame;
        lastFrame = now;
        if (previous == 0) return 0f;
        return (float) Mth.clamp((now - previous) / 1e9 * 20, 0, 5);
    }

    private void drawProfile(PoseStack poses, float partialTicks, float shade) {
        PokemonGuiUtilsKt.drawProfilePokemon(speciesId, poses, new Quaternionf(ROTATION), PoseType.PROFILE, state, partialTicks,
                MODEL_SCALE, ProfileTransformType.NONE, false, false, shade, shade, shade, 1f, 0f, 0f, 13);
    }

    private void drawSilhouette(PoseStack poses, float partialTicks, int colour) {
        ResourceLocation texture = getSilhouette(VaryingModelRepository.INSTANCE.getTexture(speciesId, state));
        if (texture == null) {
            drawProfile(poses, partialTicks, 0f);
            return;
        }

        applyTransform(poses);
        PosableModel model = poseModel(partialTicks);
        MultiBufferSource.BufferSource buffer = Minecraft.getInstance().renderBuffers().bufferSource();
        model.render(model.getContext(), poses, buffer.getBuffer(RenderType.text(texture)),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, colour);
        buffer.endBatch();
        model.setDefault();
    }

    // Has to match drawProfilePokemon or the silhouette is off
    private static void applyTransform(PoseStack poses) {
        poses.scale(MODEL_SCALE, MODEL_SCALE, -MODEL_SCALE);
        poses.translate(0f, 0f, -4f);
        poses.mulPose(new Quaternionf(ROTATION));
    }

    private PosableModel poseModel(float partialTicks) {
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
        state.updatePartialTicks(partialTicks);
        model.applyAnimations(null, state, 0f, 0f, 0f, 0f, 0f);
        return model;
    }

    private void measureBounds() {
        failed = true;
        try {
            PosableModel model = poseModel(0f);
            if (!((Object) model.getRootPart() instanceof ModelPart root)) {
                Hyperspace.LOGGER.warn("The {} model has no root part to measure", speciesId);
                model.setDefault();
                return;
            }

            PoseStack stack = new PoseStack();
            applyTransform(stack);
            Vector3f min = new Vector3f(Float.MAX_VALUE), max = new Vector3f(-Float.MAX_VALUE);
            Vector3f corner = new Vector3f();
            root.visit(stack, (pose, path, index, cube) -> {
                for (float x : new float[]{cube.minX, cube.maxX}) {
                    for (float y : new float[]{cube.minY, cube.maxY}) {
                        for (float z : new float[]{cube.minZ, cube.maxZ}) {
                            pose.pose().transformPosition(x / 16f, y / 16f, z / 16f, corner);
                            min.min(corner);
                            max.max(corner);
                        }
                    }
                }
            });
            model.setDefault();
            bounds = new Bounds(min.x, max.x, min.y, max.y);
            failed = !(max.x > min.x && max.y > min.y);
        } catch (RuntimeException e) {
            if (state.getCurrentModel() != null) state.getCurrentModel().setDefault();
            Hyperspace.LOGGER.warn("Couldn't measure the {} model", speciesId, e);
        }
    }

    private static ResourceLocation getSilhouette(ResourceLocation texture) {
        if (silhouetteTextures.containsKey(texture)) return silhouetteTextures.get(texture);
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation copy = null;
        Optional<Resource> resource = mc.getResourceManager().getResource(texture);
        if (resource.isPresent()) {
            try (InputStream in = resource.get().open()) {
                NativeImage image = NativeImage.read(in);
                image.applyToAllPixels(pixel -> pixel | 0x00FFFFFF);
                copy = Hyperspace.id("map_silhouette/" + texture.getNamespace() + "/" + texture.getPath());
                mc.getTextureManager().register(copy, new DynamicTexture(image));
            } catch (IOException e) {
                Hyperspace.LOGGER.warn("Couldn't read {} for a map silhouette: {}", texture, e.toString());
            }
        }
        silhouetteTextures.put(texture, copy);
        return copy;
    }
}
