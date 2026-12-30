package dev.hyperspacewormholes.wormholes.msd;

import com.google.gson.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.*;

final class MsdTextures {
    static byte[] addOverlay(JsonObject spec, byte[] source) throws IOException {
        BufferedImage image = readImage(source);
        BufferedImage overlay = readImage(MsdTransforms.readPatch(MsdTransforms.getText(spec, "image")));
        int left = spec.get("x").getAsInt();
        int top = spec.get("y").getAsInt();
        for (int y = 0; y < overlay.getHeight(); y++) {
            for (int x = 0; x < overlay.getWidth(); x++) {
                int argb = overlay.getRGB(x, y);
                if (argb >>> 24 != 0) image.setRGB(left + x, top + y, argb);
            }
        }
        return writeImage(image);
    }

    static byte[] dimGlow(JsonObject settings, JsonObject spec, byte[] source) throws IOException {
        double stage = spec.get("stage").getAsDouble();
        double stages = settings.get("stages").getAsDouble();
        double[] base = getDoubles(settings, "dark_base");
        double[] perBrightness = getDoubles(settings, "dark_per_brightness");
        BufferedImage image = readImage(source);
        for (JsonElement entry : settings.getAsJsonArray("glow_rects")) {
            int[] rect = entry.getAsJsonArray().asList().stream().mapToInt(JsonElement::getAsInt).toArray();
            for (int y = rect[1]; y < rect[1] + rect[3]; y++) {
                for (int x = rect[0]; x < rect[0] + rect[2]; x++) {
                    image.setRGB(x, y, dimPixel(image.getRGB(x, y), stage, stages, base, perBrightness));
                }
            }
        }
        return writeImage(image);
    }

    private static int dimPixel(int argb, double stage, double stages, double[] base, double[] perBrightness) {
        double brightness = ((argb >> 16 & 255) + (argb >> 8 & 255) + (argb & 255)) / 3.0;
        int out = argb & 0xFF000000;
        for (int i = 0; i < 3; i++) {
            int shift = 16 - 8 * i;
            int colour = argb >> shift & 255;
            double dark = base[i] + perBrightness[i] * brightness;
            out |= (int) (colour + (dark - colour) * stage / stages) << shift;
        }
        return out;
    }

    static byte[] recolour(JsonObject spec, byte[] source) throws IOException {
        JsonObject colours = spec.getAsJsonObject("colours");
        BufferedImage from = readImage(source);
        BufferedImage to = new BufferedImage(from.getWidth(), from.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < from.getHeight(); y++) {
            for (int x = 0; x < from.getWidth(); x++) {
                String colour = String.format("%08x", from.getRGB(x, y));
                if (y % 16 == 10 && x >= 4 && x < 12) colour = MsdTransforms.getText(spec, "bar");
                else if (colours.has(colour)) colour = MsdTransforms.getText(colours, colour);
                to.setRGB(x, y, Integer.parseUnsignedInt(colour, 16));
            }
        }
        return writeImage(to);
    }

    private static double[] getDoubles(JsonObject json, String key) {
        return json.getAsJsonArray(key).asList().stream().mapToDouble(JsonElement::getAsDouble).toArray();
    }

    private static BufferedImage readImage(byte[] png) throws IOException {
        BufferedImage image = ImageIO.read(new MemoryCacheImageInputStream(new ByteArrayInputStream(png)));
        if (image == null) throw new IOException("not a PNG");
        return image;
    }

    private static byte[] writeImage(BufferedImage image) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            if (!ImageIO.write(image, "png", out)) throw new IOException("no PNG writer");
        }
        return bytes.toByteArray();
    }
}
