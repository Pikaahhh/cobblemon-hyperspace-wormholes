package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.api.snowstorm.BedrockParticleOptions;
import com.cobblemon.mod.common.client.particle.BedrockParticleOptionsRepository;
import com.cobblemon.mod.common.particle.SnowstormParticleReader;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.io.Reader;
import java.util.Map;

/** Adds a version of Cobblemon's stat boost particle without its sound, for the Ultra Warp Ride. */
@Mixin(value = BedrockParticleOptionsRepository.class, remap = false)
public class QuietStatBoostMixin {
    @Unique
    private static final ResourceLocation STAT_BOOST = ResourceLocation.fromNamespaceAndPath("cobblemon",
            "bedrock/particles/generic/statup_actor.particle.json");

    @Shadow @Final private static Map<ResourceLocation, BedrockParticleOptions> effects;

    @Inject(method = "loadEffects", at = @At("TAIL"))
    private void hyperspace_wormholes$addQuietStatBoost(ResourceManager resources, CallbackInfo ci) {
        try (Reader reader = resources.openAsReader(STAT_BOOST)) {
            JsonObject file = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject effect = file.getAsJsonObject("particle_effect");
            ResourceLocation id = Wormholes.id("statup_quiet");
            effect.getAsJsonObject("description").addProperty("identifier", id.toString());
            effect.getAsJsonObject("components").getAsJsonObject("minecraft:emitter_lifetime_events")
                    .getAsJsonArray("creation_event").remove(new JsonPrimitive("event_sound"));
            effects.put(id, SnowstormParticleReader.INSTANCE.loadEffect(file));
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't load the stat boost particle", e);
        }
    }
}
