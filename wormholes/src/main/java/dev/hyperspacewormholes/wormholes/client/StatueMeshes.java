package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.client.render.RenderStages;
import dev.hyperspacewormholes.wormholes.ride.PlantXurkitrees;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import org.joml.Matrix4f;

public final class StatueMeshes {
    private static final Map<Entity, StatueMesh> MESHES = new IdentityHashMap<>();
    private static ClientLevel level;

    private record Part(RenderType type, VertexBuffer buffer) {}

    private record StatueMesh(List<Part> parts, int light, float yaw, float height) {
        boolean fits(PokemonEntity statue, int newLight) {
            return light == newLight && yaw == statue.yBodyRot && height == statue.getBbHeight();
        }

        void close() {
            parts.forEach(part -> part.buffer.close());
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, event -> {
            if (event.getLevel().isClientSide()) drop(event.getEntity());
        });
        RenderStages.start(event -> {
            ClientLevel world = Minecraft.getInstance().level;
            if (world == level) return;
            MESHES.values().forEach(StatueMesh::close);
            MESHES.clear();
            level = world;
        });
    }

    private static void drop(Entity entity) {
        StatueMesh mesh = MESHES.remove(entity);
        if (mesh != null) mesh.close();
    }

    public static boolean draw(Entity entity, PoseStack pose, int light, Consumer<MultiBufferSource> render) {
        if (!(entity instanceof PokemonEntity pokemon)) return false;
        if (!pokemon.getAspects().contains(PlantXurkitrees.STATUE) || ShaderPacks.isInUse()) {
            drop(pokemon);
            return false;
        }
        StatueMesh mesh = MESHES.get(pokemon);
        if (mesh == null || !mesh.fits(pokemon, light)) {
            drop(pokemon);
            mesh = new StatueMesh(buildParts(render), light, pokemon.yBodyRot, pokemon.getBbHeight());
            MESHES.put(pokemon, mesh);
        }

        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
        for (Part part : mesh.parts) {
            part.type.setupRenderState();
            part.buffer.bind();
            part.buffer.drawWithShader(modelView, RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
            part.type.clearRenderState();
        }
        VertexBuffer.unbind();
        return true;
    }

    private static List<Part> buildParts(Consumer<MultiBufferSource> render) {
        List<ByteBufferBuilder> memory = new ArrayList<>();
        Map<RenderType, BufferBuilder> builders = new LinkedHashMap<>();
        render.accept(type -> builders.computeIfAbsent(type, t -> {
            memory.add(new ByteBufferBuilder(1 << 16));
            return new BufferBuilder(memory.getLast(), t.mode(), t.format());
        }));

        List<Part> parts = new ArrayList<>();
        builders.forEach((type, builder) -> {
            MeshData mesh = builder.build();
            if (mesh == null) return;
            VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            buffer.bind();
            buffer.upload(mesh);
            parts.add(new Part(type, buffer));
        });
        VertexBuffer.unbind();
        memory.forEach(ByteBufferBuilder::close);
        return parts;
    }
}
