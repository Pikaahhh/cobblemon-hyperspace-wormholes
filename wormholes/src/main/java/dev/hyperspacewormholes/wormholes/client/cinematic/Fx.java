package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.cobblemon.mod.common.client.render.MatrixWrapper;
import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.client.render.models.blockbench.animation.PrimaryAnimation;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.*;
import com.cobblemon.mod.common.client.render.models.blockbench.pose.Bone;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.SmoothCurve;
import dev.hyperspacewormholes.wormholes.client.UltraWorldMusic;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

final class Fx {
    static float ramp(double frame, double from, double to) {
        return (float) Mth.clamp((frame - from) / (to - from), 0, 1);
    }

    static float smooth(double frame, double from, double to) {
        return SmoothCurve.ease(ramp(frame, from, to));
    }

    static float fade(double frame, double fadeIn, double full, double fadeOut, double gone) {
        return smooth(frame, fadeIn, full) * (1 - smooth(frame, fadeOut, gone));
    }

    static int toArgb(float alpha, int rgb) {
        return ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | rgb;
    }

    static void tintScreen(GuiGraphics g, float alpha, int rgb) {
        if (alpha > 0.002f) g.fill(0, 0, g.guiWidth(), g.guiHeight(), toArgb(alpha, rgb));
    }

    static SoundInstance playSound(String sound, SoundSource source, float volume) {
        SoundInstance playing = new SimpleSoundInstance(Wormholes.id(sound), source, volume, 1f,
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        Minecraft.getInstance().getSoundManager().play(playing);
        return playing;
    }

    static SoundInstance playMusic(String sound) {
        Minecraft.getInstance().getMusicManager().stopPlaying();
        SoundInstance music = playSound(sound, SoundSource.MASTER, 1f);
        UltraWorldMusic.holdReactiveMusic(music);
        return music;
    }

    static boolean isBlocked(Vec3 pos) {
        ClientLevel level = Minecraft.getInstance().level;
        for (double dy : new double[]{-0.2, 0, 0.2}) {
            BlockPos block = BlockPos.containing(pos.x, pos.y + dy, pos.z);
            if (!level.getBlockState(block).getCollisionShape(level, block).isEmpty()) return true;
        }
        return false;
    }

    static boolean canSee(Vec3 from, Vec3 to) {
        ClipContext line = new ClipContext(to, from, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty());
        return Minecraft.getInstance().level.clip(line).getType() == HitResult.Type.MISS;
    }

    static boolean isHidden(Vec3 from, Vec3 subject) {
        return isBlocked(from) || !canSee(from, subject);
    }

    static Vec3 moveCloser(Vec3 pos, Vec3 subject, double share) {
        return subject.add(pos.subtract(subject).scale(share));
    }

    static double findClearShare(Vec3 pos, Vec3 subject, double minShare) {
        double share = 1;
        while (share > minShare && isHidden(moveCloser(pos, subject, share), subject)) share -= 0.05;
        return Math.max(share, minShare);
    }

    static void forEachCube(PosableModel model, PosableState state, CubeVisitor visitor) {
        MatrixWrapper root = state.getLocatorStates().get("root");
        if (root == null) return;
        PoseStack pose = new PoseStack();
        pose.last().pose().set(root.getMatrix()).rotateZ(-180f * Mth.DEG_TO_RAD);
        for (Map.Entry<String, Bone> child : model.getRootPart().getChildren().entrySet()) {
            boolean isCore = child.getKey().startsWith("core");
            if ((Object) child.getValue() instanceof ModelPart part) {
                part.visit(pose, (at, path, index, cube) -> visitor.visit(at.pose(), cube, isCore || path.contains("/core")));
            }
        }
    }

    interface CubeVisitor {
        void visit(Matrix4f pose, ModelPart.Cube cube, boolean isCore);
    }

    static final class NecrozmaMotion {
        private static final String ANIMATIONS = "necrozma_ultraburst";
        // Cobblemon drops an animation as soon as it reaches the end
        private static final float END_MARGIN = 0.1f;
        private PrimaryAnimation primary;
        private BedrockActiveAnimation active;
        private String name;

        void play(PokemonEntity necrozma, String name, float seconds, boolean holdEnd) {
            PosableState state = (PosableState) necrozma.getDelegate();
            boolean isPlaying = state.getPrimaryAnimation() == primary && name.equals(this.name);
            BedrockAnimation animation;
            if (isPlaying) animation = active.getAnimation();
            else animation = findAnimation(name);
            if (animation == null) return;
            if (holdEnd) seconds = Math.min(seconds, (float) animation.getAnimationLength() - END_MARGIN);

            float startedAt = state.getAnimationSeconds() - state.getPartialTicks() / 20f - seconds;
            if (isPlaying && Math.abs(active.getStartedSeconds() - startedAt) <= 1e-3f) return;
            if (!isPlaying) {
                if (seconds < 0 || seconds >= animation.getAnimationLength()) return;
                active = new BedrockActiveAnimation(animation);
                primary = new PrimaryAnimation(active, t -> 1f, Set.of(), false);
                state.addPrimaryAnimation(primary);
                this.name = name;
            }
            active.setStartedSeconds(startedAt);
            primary.setStarted(startedAt);
        }

        private static @Nullable BedrockAnimation findAnimation(String name) {
            return BedrockAnimationRepository.INSTANCE.getAnimationOrNull(ANIMATIONS, "animation." + ANIMATIONS + "." + name);
        }

        void stop(PokemonEntity necrozma) {
            PosableState state = (PosableState) necrozma.getDelegate();
            if (state.getPrimaryAnimation() == primary) state.setPrimaryAnimation(null);
        }
    }
}
