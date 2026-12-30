package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.client.sound.BattleMusicController;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.hyperspace.HyperspaceMusic;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
import javax.sound.sampled.AudioFormat;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.*;
import org.jetbrains.annotations.Nullable;

public final class UltraWorldMusic extends LoopingSound implements FabricSoundInstance {
    private static final int HOLD_TICKS = 20;
    private static final int FIGHT_HOLD_TICKS = 200;
    private static final int RETRY_TICKS = 40;
    private static final float FADE_PER_TICK = 0.025f;
    private static final float ARRIVAL_FADE_PER_TICK = 0.05f;
    private static @Nullable UltraWorldMusic current;
    private static int retryTicks;
    private static int ticksSinceHold = Integer.MAX_VALUE;
    private static @Nullable Method reactiveHold;
    private static boolean lookedForReactive;

    private final float fadeInPerTick;
    private boolean fading;

    private UltraWorldMusic(SoundEvent theme, boolean fadeIn, float fadeInPerTick) {
        super(theme, SoundSource.MUSIC);
        if (fadeIn) volume = 0;
        this.fadeInPerTick = fadeInPerTick;
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(UltraWorldMusic::update);
    }

    public static boolean isPlaying() {
        return current != null && Minecraft.getInstance().getSoundManager().isActive(current);
    }

    static boolean isPlayingHere() {
        return isPlaying() && !current.fading;
    }

    public static @Nullable UltraWorldMusic getCurrent() {
        return current;
    }

    private static void update(Minecraft mc) {
        if (retryTicks > 0) retryTicks--;
        if (mc.player == null) ticksSinceHold = Integer.MAX_VALUE;
        else if (hasSomethingElseOn(mc)) ticksSinceHold = 0;
        else if (ticksSinceHold < Integer.MAX_VALUE) ticksSinceHold++;
        boolean held = ticksSinceHold < HOLD_TICKS || ticksSinceHold < FIGHT_HOLD_TICKS && isFusedNecrozmaNearby(mc);
        if (held && current != null) {
            mc.getSoundManager().stop(current);
            current = null;
        }
        if (!isPlaying()) current = null;

        boolean silent = mc.player == null || UltraWormholeMusic.isPlayingForRide() || held;
        SoundEvent theme = silent ? SoundEvents.EMPTY : getTheme(mc);
        if (current != null) {
            current.fading = !theme.getLocation().equals(current.getLocation());
            return;
        }
        if (theme != SoundEvents.EMPTY && retryTicks <= 0) start(mc, theme);
    }

    private static boolean hasSomethingElseOn(Minecraft mc) {
        return mc.getSoundManager().isActive(BattleMusicController.INSTANCE.getMusic()) || Cinematics.isShowing()
                || NecrozmaWeakened.isAnyDefeated();
    }

    private static void start(Minecraft mc, SoundEvent theme) {
        retryTicks = RETRY_TICKS;
        mc.getMusicManager().stopPlaying();
        boolean wasHeld = ticksSinceHold < Integer.MAX_VALUE;
        boolean arriving = UltraWormholeMusic.isPlaying();
        if (wasHeld) Wormholes.LOGGER.debug("[music] {} fades back in {} ticks after the last hold", theme.getLocation(), ticksSinceHold);
        current = new UltraWorldMusic(theme, arriving || wasHeld, arriving ? ARRIVAL_FADE_PER_TICK : FADE_PER_TICK);
        ticksSinceHold = Integer.MAX_VALUE;
        mc.getSoundManager().play(current);
        holdReactiveMusic(current);
    }

    private static boolean isFusedNecrozmaNearby(Minecraft mc) {
        return !mc.level.getEntitiesOfClass(PokemonEntity.class, mc.player.getBoundingBox().inflate(64),
                pokemon -> pokemon.getOwner() == null && NecrozmaWeakened.isFused(pokemon)).isEmpty();
    }

    public static boolean keepsThemeOver(SoundInstance battleMusic) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.level != null && !UltraWormholeMusic.isPlayingForRide()
                && !HyperspaceMusic.hasSong(battleMusic) && getTheme(mc) != SoundEvents.EMPTY;
    }

    private static SoundEvent getTheme(Minecraft mc) {
        return mc.level.getBiome(mc.player.blockPosition()).value().getBackgroundMusic()
                .map(music -> music.getEvent().value())
                .filter(theme -> theme.getLocation().getNamespace().equals(Wormholes.MOD_ID))
                .orElse(SoundEvents.EMPTY);
    }

    // Reactive Music plays its own songs over ours unless it's told to wait
    public static void holdReactiveMusic(SoundInstance sound) {
        if (!lookedForReactive) findReactiveHold();
        if (reactiveHold == null) return;
        try {
            reactiveHold.invoke(null, sound, true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't ask Reactive Music to hold its music", e);
            reactiveHold = null;
        }
    }

    private static void findReactiveHold() {
        lookedForReactive = true;
        if (!FabricLoader.getInstance().isModLoaded("reactivemusic")) return;
        try {
            reactiveHold = Class.forName("circuitlord.reactivemusic.ReactiveMusic")
                    .getMethod("trackSoundMuteMusic", SoundInstance.class, boolean.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't find Reactive Music's music hold", e);
        }
    }

    @Override
    public void tick() {
        volume = fading ? volume - FADE_PER_TICK : Math.min(1f, volume + fadeInPerTick);
        if (fading && volume <= 0.001f) stop();
    }

    @Override
    public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary loader, ResourceLocation id, boolean repeatInstantly) {
        ResourceLocation intro = id.withPath(path -> path.replace(".ogg", "_intro.ogg"));
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        if (resources.getResource(intro).isEmpty()) return loader.getStream(id, repeatInstantly);
        return CompletableFuture.supplyAsync(() -> {
            try {
                return new IntroThenLoop(new JOrbisAudioStream(resources.open(intro)),
                        new LoopingAudioStream(JOrbisAudioStream::new, resources.open(id)));
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, Util.nonCriticalIoPool());
    }

    private static final class IntroThenLoop implements AudioStream {
        private final AudioStream loop;
        private AudioStream playing;

        private IntroThenLoop(AudioStream intro, AudioStream loop) {
            playing = intro;
            this.loop = loop;
        }

        @Override
        public AudioFormat getFormat() {
            return playing.getFormat();
        }

        @Override
        public ByteBuffer read(int expectedSize) throws IOException {
            ByteBuffer data = playing.read(expectedSize);
            if (data.hasRemaining() || playing == loop) return data;
            playing.close();
            playing = loop;
            return loop.read(expectedSize);
        }

        @Override
        public void close() throws IOException {
            if (playing != loop) playing.close();
            loop.close();
        }
    }
}
