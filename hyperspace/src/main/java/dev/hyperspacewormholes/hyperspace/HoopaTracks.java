package dev.hyperspacewormholes.hyperspace;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public final class HoopaTracks {
    private static final int POSE_LENGTH = 8;
    private static final int MAX_WAIT_TICKS = 40;
    private static final List<Track> tracks = new ArrayList<>();

    private HoopaTracks() {}

    private static final class Track {
        final HoopaRings.DisplayPosesPacket packet;
        int index;
        int waitTicks;

        Track(HoopaRings.DisplayPosesPacket packet) {
            this.packet = packet;
        }
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(HoopaRings.DisplayPosesPacket.TYPE, (packet, context) ->
                tracks.add(new Track(packet)));
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            if (mc.level == null) tracks.clear();
            if (!mc.isPaused()) tracks.removeIf(track -> !tickTrack(mc.level, track));
        });
    }

    private static boolean tickTrack(ClientLevel level, Track track) {
        List<Float> poses = track.packet.poses();
        int i = track.index;
        if (!(level.getEntity(track.packet.entityId()) instanceof Display display)) {
            // The poses can get here before the ring does. If it's gone halfway through it won't come back
            track.waitTicks++;
            return i == 0 && track.waitTicks <= MAX_WAIT_TICKS;
        }

        Vec3 position = new Vec3(poses.get(i), poses.get(i + 1), poses.get(i + 2));
        Quaternionf rotation = new Quaternionf(poses.get(i + 3), poses.get(i + 4), poses.get(i + 5), poses.get(i + 6));
        HoopaRings.moveDisplay(display, HoopaRings.createPose(position, rotation, poses.get(i + 7)), 1);
        track.index += POSE_LENGTH;
        return track.index < poses.size();
    }
}
