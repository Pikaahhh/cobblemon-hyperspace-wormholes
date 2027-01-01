package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.Map;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.*;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.io.input.CloseShieldInputStream;
import org.jetbrains.annotations.Nullable;

public final class SeamlessLoopStream implements AudioStream {
    private static final int FADE = 256;
    private static final int MAX_RESTARTS = 4;
    private static final String MUSIC = "hyperspace_wormholes:sounds/music/";
    // Counted in frames of the file. A stereo file has two samples in each
    private static final Map<String, Loop> LOOPS = Map.of(
            MUSIC + "ultra_wormhole.ogg", new Loop(695424, 3137886, 44100),
            MUSIC + "usum/ultra_necrozma_battle.ogg", new Loop(516096, 3233405, 32728),
            MUSIC + "usum/necrozma_fused_battle.ogg", new Loop(14336, 2732000, 32728),
            MUSIC + "usum/ultra_beast_battle.ogg", new Loop(329728, 2746564, 32728),
            MUSIC + "za/hoopa_unbound_battle.ogg", new Loop(1984000, 8896000, 48000),
            MUSIC + "za/hyperspace_lumiose_field.ogg", new Loop(528000, 3792000, 48000),
            MUSIC + "za/hyperspace_lumiose_field_2.ogg", new Loop(0, 4464000, 48000),
            MUSIC + "za/hyperspace_special_field.ogg", new Loop(288320, 1872320, 48000));

    public record Loop(long start, long end, int fade, int rate) {
        private Loop(long start, long end, int rate) {
            this(start, end, FADE, rate);
        }
    }

    private final BufferedInputStream input;
    private final Loop loop;
    private final int channels;
    // Fades out the bit after the loop's end over the start to stop it clicking
    private final float[] tail;
    private JOrbisAudioStream decoder;
    private long position;
    private boolean repeating;

    public SeamlessLoopStream(InputStream in, Loop loop) throws IOException {
        input = new BufferedInputStream(in);
        input.mark(Integer.MAX_VALUE);
        decoder = new JOrbisAudioStream(CloseShieldInputStream.wrap(input));
        channels = getFormat().getChannels();
        int rate = Math.round(getFormat().getSampleRate());
        if (rate != loop.rate) {
            Wormholes.LOGGER.warn("[music] {} Hz file where its loop points are for {} Hz: looping the whole file instead",
                    rate, loop.rate);
            loop = new Loop(0, Long.MAX_VALUE / 4, 0, rate);
        }
        this.loop = loop;
        tail = new float[loop.fade * channels];
    }

    public static @Nullable Loop getLoop(ResourceLocation file) {
        return LOOPS.get(file.toString());
    }

    @Override
    public AudioFormat getFormat() {
        return decoder.getFormat();
    }

    @Override
    public ByteBuffer read(int expectedSize) throws IOException {
        ChunkedSampleByteBuf out = new ChunkedSampleByteBuf(expectedSize + 8192);
        int restarts = 0;
        while (out.size() < expectedSize) {
            boolean hasMore = decoder.readChunk(sample -> addSample(sample, out));
            if (hasMore && position < (loop.end + loop.fade) * channels) continue;

            restarts++;
            if (restarts > MAX_RESTARTS) break;
            decoder.close();
            input.reset();
            decoder = new JOrbisAudioStream(CloseShieldInputStream.wrap(input));
            position = 0;
            repeating = true;
        }
        return out.get();
    }

    private void addSample(float sample, ChunkedSampleByteBuf out) {
        long index = position++;
        long frame = index / channels;
        long sinceStart = frame - loop.start;
        if (frame >= loop.end) {
            if (frame < loop.end + loop.fade) tail[(int) (index - loop.end * channels)] = sample;
        } else if (!repeating || sinceStart >= loop.fade) {
            out.accept(sample);
        } else if (sinceStart >= 0) {
            float weight = (sinceStart + 0.5f) / loop.fade;
            out.accept(tail[(int) (index - loop.start * channels)] * (1 - weight) + sample * weight);
        }
    }

    @Override
    public void close() throws IOException {
        decoder.close();
        input.close();
    }
}
