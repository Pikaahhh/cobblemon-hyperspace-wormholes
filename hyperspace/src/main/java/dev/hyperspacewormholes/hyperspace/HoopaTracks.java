package dev.hyperspacewormholes.hyperspace;

import com.mojang.math.Transformation;
import dev.hyperspacewormholes.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Moves Hoopa's rings on the client. The server sends every pose up front, since one packet every couple of
 * ticks stutters.
 */
public final class HoopaTracks {
    private static final int WAIT = 40;
    private static final List<Playing> playing = new ArrayList<>();

    private HoopaTracks() {
    }

    private static final class Playing {
        final int entity;
        final float[] poses;
        int at, waited;

        Playing(int entity, float[] poses) {
            this.entity = entity;
            this.poses = poses;
        }
    }

    public static void register() {
        Packets.onClient(HoopaSummon.Track.TYPE, payload -> playing.add(new Playing(payload.entity(), payload.poses())));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                playing.clear();
                return;
            }
            if (mc.isPaused()) return;
            for (Iterator<Playing> it = playing.iterator(); it.hasNext(); ) {
                Playing p = it.next();
                Entity entity = mc.level.getEntity(p.entity);
                if (!(entity instanceof Display display)) {
                    // the payload can get here before the ring does
                    if (++p.waited > WAIT || p.at > 0) it.remove();
                    continue;
                }
                float[] f = p.poses;
                int i = p.at;
                HoopaFeed.pose(display, new Transformation(new Vector3f(f[i], f[i + 1], f[i + 2]), new Quaternionf(f[i + 3], f[i + 4], f[i + 5], f[i + 6]),
                        new Vector3f(f[i + 7], f[i + 7], f[i + 7]), new Quaternionf()), 1);
                p.at += HoopaSummon.POSE;
                if (p.at >= f.length) it.remove();
            }
        });
    }
}
