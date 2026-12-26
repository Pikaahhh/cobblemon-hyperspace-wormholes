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

/** Moves Hoopa's rings smoothly on the client. */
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
                Playing track = it.next();
                Entity entity = mc.level.getEntity(track.entity);
                if (!(entity instanceof Display display)) {
                    if (++track.waited > WAIT || track.at > 0) it.remove();
                    continue;
                }
                float[] poses = track.poses;
                int i = track.at;
                Vector3f position = new Vector3f(poses[i], poses[i + 1], poses[i + 2]);
                Quaternionf turn = new Quaternionf(poses[i + 3], poses[i + 4], poses[i + 5], poses[i + 6]);
                float size = poses[i + 7];
                HoopaFeed.pose(display, new Transformation(position, turn, new Vector3f(size, size, size), new Quaternionf()), 1);
                track.at += HoopaSummon.POSE;
                if (track.at >= poses.length) it.remove();
            }
        });
    }
}
