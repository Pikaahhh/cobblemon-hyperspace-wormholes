package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.sound.BattleMusicController;
import com.cobblemon.mod.common.client.sound.instances.BattleMusicInstance;
import com.mojang.blaze3d.audio.Channel;
import dev.hyperspacewormholes.wormholes.client.SeamlessLoopStream;
import dev.hyperspacewormholes.wormholes.mixin.SoundEngineAccessor;
import dev.hyperspacewormholes.wormholes.mixin.SoundManagerAccessor;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.client.sounds.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;

public class HyperspaceMusic {
    private static final int BLEND_TICKS = 120;
    private static final int RETURN_TICKS = 60;
    // Volume, then seconds if the file has no loop
    private static final Mix UNKNOWN = new Mix(0.75f, 0);
    private static final Map<String, Mix> MIXES = Map.of(
            "hyperspace_wormholes:sounds/music/hyperspace.ogg", new Mix(0.75f, 203),
            "hyperspace_wormholes:sounds/music/dream_az.ogg", new Mix(0.6f, 212),
            "hyperspace_wormholes:sounds/music/za/hyperspace_lumiose_field.ogg", new Mix(0.7f, 0),
            "hyperspace_wormholes:sounds/music/za/hyperspace_lumiose_field_2.ogg", new Mix(0.51f, 0),
            "hyperspace_wormholes:sounds/music/za/hyperspace_special_field.ogg", new Mix(1f, 0));

    private static final List<Track> tracks = new ArrayList<>();
    private static int songIndex = -1;
    private static boolean reactiveMusicOff;
    private static boolean glitched;
    private static boolean battleMusicPlaying;

    private record Mix(float volume, int seconds) {}

    private static class Track extends AbstractTickableSoundInstance {
        private final float songVolume;
        private int fadeAt = Integer.MAX_VALUE;
        private int age;
        private int glitchTicksLeft;
        private int glitchTicks;
        private float glitchVolume;
        private float returnVolume = 1;
        private boolean cutOut;

        Track(SoundEvent event, SoundManager manager) {
            super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
            resolve(manager);
            Mix mix = sound == null ? UNKNOWN : MIXES.getOrDefault(sound.getPath().toString(), UNKNOWN);
            SeamlessLoopStream.Loop loop = sound == null ? null : SeamlessLoopStream.getLoop(sound.getPath());
            songVolume = mix.volume;
            volume = songVolume / BLEND_TICKS; // Sounds that start at 0 don't play at all
            if (loop != null) {
                looping = true;
                delay = 0;
                double samples = loop.end() + (double) (loop.end() - loop.start());
                fadeAt = (int) Math.round(samples / loop.rate() * 20);
            } else if (mix.seconds > 0) {
                fadeAt = mix.seconds * 20 - BLEND_TICKS;
            }
        }

        @Override
        public void tick() {
            if (glitchTicks > 0) {
                tickGlitch();
                return;
            }
            if (battleMusicPlaying) {
                volume = 0;
                returnVolume = 0;
                return;
            }
            age++;
            returnVolume = Math.min(1f, returnVolume + 1f / RETURN_TICKS);
            float blend = Math.min(1f, age / (float) BLEND_TICKS);
            if (isBlending()) blend = Math.min(blend, 1f - (age - fadeAt) / (float) BLEND_TICKS);
            volume = songVolume * returnVolume * Mth.sin(Math.max(0f, blend) * Mth.HALF_PI);
            if (isBlending() && age - fadeAt >= BLEND_TICKS) stop();
        }

        private void tickGlitch() {
            float progress = 1f - glitchTicksLeft / (float) glitchTicks;
            if (glitchTicksLeft % 3 == 0) {
                cutOut = random.nextFloat() < 0.15f + 0.6f * progress;
                pitch = Mth.clamp(1f - 0.5f * progress + (random.nextFloat() - 0.5f) * (0.1f + 0.8f * progress), 0.5f, 1.5f);
            }
            volume = cutOut ? 0f : glitchVolume * (1f - progress * progress);
            glitchTicksLeft--;
            if (glitchTicksLeft <= 0) stop();
        }

        void startGlitch(int ticks) {
            if (ticks <= 0 || glitchTicks > 0) return;
            glitchTicks = ticks;
            glitchTicksLeft = ticks;
            glitchVolume = volume;
        }

        boolean isBlending() {
            return age >= fadeAt;
        }

        void stopNow() {
            stop();
        }
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HyperspaceMusic::tick);
    }

    public static boolean isInside() {
        Minecraft client = Minecraft.getInstance();
        return client.level != null && client.level.dimension() == Hyperspace.HYPERSPACE;
    }

    public static boolean hasSong(SoundInstance theme) {
        WeighedSoundEvents songs = Minecraft.getInstance().getSoundManager().getSoundEvent(theme.getLocation());
        return songs != null && songs.getWeight() > 0;
    }

    static void startGlitch(int ticks) {
        glitched = ticks > 0;
        tracks.forEach(track -> track.startGlitch(ticks));
    }

    private static void tick(Minecraft client) {
        if (!isInside()) {
            tracks.forEach(Track::stopNow);
            tracks.forEach(client.getSoundManager()::stop);
            tracks.clear();
            battleMusicPlaying = false;
            glitched = false;
            songIndex = -1;
            return;
        }
        if (!reactiveMusicOff) turnOffReactiveMusic();
        client.getMusicManager().stopPlaying();
        tracks.removeIf(track -> !client.getSoundManager().isActive(track));
        BattleMusicInstance theme = BattleMusicController.INSTANCE.getMusic();
        boolean battleSong = client.getSoundManager().isActive(theme);
        battleMusicPlaying = battleSong && !theme.isFading();
        if (glitched) return;

        if (!battleSong && tracks.size() < 2 && tracks.stream().allMatch(Track::isBlending)) {
            List<SoundEvent> songs = ModSounds.HYPERSPACE_SONGS;
            if (songIndex < 0) songIndex = client.level.getRandom().nextInt(songs.size());
            else songIndex = (songIndex + 1) % songs.size();
            Track next = new Track(songs.get(songIndex), client.getSoundManager());
            tracks.add(next);
            client.getSoundManager().play(next);
        } else if (!battleMusicPlaying && (battleSong || CobblemonClient.INSTANCE.getBattle() != null)) {
            tracks.forEach(track -> unpause(client, track));
        }
    }

    // Cobblemon pauses all other music when a battle starts
    private static void unpause(Minecraft client, Track track) {
        ChannelAccess.ChannelHandle handle = ((SoundEngineAccessor) ((SoundManagerAccessor) client.getSoundManager())
                .hyperspace_wormholes$getSoundEngine()).hyperspace_wormholes$getInstanceToChannel().get(track);
        if (handle != null) handle.execute(Channel::unpause);
    }

    @SuppressWarnings("unchecked")
    private static void turnOffReactiveMusic() {
        reactiveMusicOff = true;
        try {
            Object config = Class.forName("circuitlord.reactivemusic.ReactiveMusic").getField("config").get(null);
            List<String> blacklist = (List<String>) config.getClass().getField("blacklistedDimensions").get(config);
            String id = Hyperspace.HYPERSPACE.location().toString();
            if (!blacklist.contains(id)) blacklist.add(id);
        } catch (Throwable notInstalled) {}
    }
}
