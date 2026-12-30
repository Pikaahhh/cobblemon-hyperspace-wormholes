package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;

public class RideFlightSounds extends LoopingSound {
    private static final float FLIGHT_PITCH = 1.2f;

    private RideFlightSounds(String sound) {
        super(SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("cobblemon", sound)),
                SoundSource.NEUTRAL);
        volume = 0.01f;
        pitch = FLIGHT_PITCH;
    }

    public static List<RideFlightSounds> forMount(RideLegend mount) {
        RideFlightSounds wind = new RideFlightSounds("ride.loop.wind.stereo");
        if (mount == RideLegend.LUNALA) return List.of(wind, new RideFlightSounds("ride.loop.leather.stereo"));
        return List.of(wind);
    }

    @Override
    public void tick() {
        if (!RideClient.isActive()) {
            stop();
            return;
        }
        float rush = (RideClient.getSpeed() - WarpTunnel.CRUISE_SPEED) / (WarpTunnel.BOOST_SPEED - WarpTunnel.CRUISE_SPEED);
        volume = Math.min(1f, RideClient.getTime(0) / 30f);
        pitch = FLIGHT_PITCH + 0.2f * Mth.clamp(rush, 0f, 1f);
    }
}
