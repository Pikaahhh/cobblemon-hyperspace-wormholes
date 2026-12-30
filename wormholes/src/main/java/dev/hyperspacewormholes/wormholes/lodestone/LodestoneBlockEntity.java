package dev.hyperspacewormholes.wormholes.lodestone;

import dev.hyperspacewormholes.wormholes.ride.UltraDimensions;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Nameable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class LodestoneBlockEntity extends BlockEntity implements Nameable {
    private @Nullable Component name;
    public float labelFade;
    public double labelUpdatedAt;

    public LodestoneBlockEntity(BlockPos pos, BlockState state) {
        super(Lodestones.BLOCK_ENTITY.get(), pos, state);
    }

    @Override
    public Component getName() {
        return name != null ? name : getBlockState().getBlock().getName();
    }

    @Override
    public @Nullable Component getCustomName() {
        return name;
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        updateIndex();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        name = null;
        if (tag.contains("CustomName", Tag.TAG_STRING)) name = parseCustomNameSafe(tag.getString("CustomName"), registries);
        updateIndex();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (name != null) tag.putString("CustomName", Component.Serializer.toJson(name, registries));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput components) {
        super.applyImplicitComponents(components);
        name = components.get(DataComponents.CUSTOM_NAME);
        updateIndex();
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(DataComponents.CUSTOM_NAME, name);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("CustomName");
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    private void updateIndex() {
        if (level instanceof ServerLevel server && !UltraDimensions.isUltra(server)) {
            LodestoneIndex.get(server.getServer()).set(GlobalPos.of(server.dimension(), worldPosition), name);
        }
    }
}
