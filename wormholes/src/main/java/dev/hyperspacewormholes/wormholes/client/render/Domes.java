package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

public final class Domes {
    private static final int RINGS = 24;
    private static final int SEGMENTS = 48;
    private static final float[] COS_LAT = Draw.buildTable(RINGS + 1, k -> Math.cos(Math.PI * k / RINGS - Math.PI / 2));
    private static final float[] SIN_LAT = Draw.buildTable(RINGS + 1, k -> Math.sin(Math.PI * k / RINGS - Math.PI / 2));
    private static final float[] COS_LON = Draw.buildTable(SEGMENTS + 1, k -> Math.cos(Math.PI * 2 * k / SEGMENTS));
    private static final float[] SIN_LON = Draw.buildTable(SEGMENTS + 1, k -> Math.sin(Math.PI * 2 * k / SEGMENTS));

    public static void drawSphere(VertexConsumer out, Vector3f centre, float radius, float alpha) {
        for (int i = 0; i < RINGS; i++) {
            for (int j = 0; j < SEGMENTS; j++) {
                addVertex(out, centre, radius, i, j, alpha);
                addVertex(out, centre, radius, i + 1, j, alpha);
                addVertex(out, centre, radius, i + 1, j + 1, alpha);
                addVertex(out, centre, radius, i, j + 1, alpha);
            }
        }
    }

    private static void addVertex(VertexConsumer out, Vector3f centre, float radius, int lat, int lon, float alpha) {
        float ring = COS_LAT[lat] * radius;
        float x = centre.x + ring * COS_LON[lon];
        float y = centre.y + SIN_LAT[lat] * radius;
        float z = centre.z + ring * SIN_LON[lon];
        out.addVertex(x, y, z).setColor(0, 0, 0, alpha);
    }
}
