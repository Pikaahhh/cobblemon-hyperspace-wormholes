package dev.hyperspacewormholes.wormholes.boss;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

record BossSave(ResourceLocation def, String variant, int form, boolean ultimateUsed, boolean ultimateUsedTwice, boolean hard,
                double hpPerTrainer, double hpFraction, boolean catching, Vec3 home, float yaw) {
    static BossSave createNew(BossDef def, String variant, double hpPerTrainer, Vec3 home, float yaw) {
        return new BossSave(def.id, variant, -1, false, false, false, hpPerTrainer, 1, false, home, yaw);
    }

    static BossSave read(CompoundTag tag, Entity entity) {
        // Keep the id if the datapack is gone and the boss works again once it's back
        ResourceLocation def = Objects.requireNonNullElse(ResourceLocation.tryParse(tag.getString("def")), Wormholes.id("custom"));
        Vec3 home = new Vec3(getNumber(tag, "x", entity.getX()), getNumber(tag, "y", entity.getY()), getNumber(tag, "z", entity.getZ()));
        return new BossSave(def, tag.getString("variant"), (int) getNumber(tag, "form", -1), tag.getBoolean("ultimate"),
                tag.getBoolean("ultimateAgain"), tag.getBoolean("hard"), getNumber(tag, "perTrainer", BossConfig.get().hpPerTrainer),
                getNumber(tag, "fraction", 1), tag.getBoolean("catching"), home, (float) getNumber(tag, "yaw", entity.getYRot()));
    }

    private static double getNumber(CompoundTag tag, String key, double fallback) {
        if (tag.contains(key)) return tag.getDouble(key);
        return fallback;
    }

    CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        tag.putString("def", def.toString());
        if (!variant.isEmpty()) tag.putString("variant", variant);
        tag.putInt("form", form);
        tag.putBoolean("ultimate", ultimateUsed);
        tag.putBoolean("hard", hard);
        tag.putBoolean("ultimateAgain", ultimateUsedTwice);
        tag.putDouble("perTrainer", hpPerTrainer);
        tag.putDouble("fraction", hpFraction);
        tag.putBoolean("catching", catching);
        tag.putDouble("x", home.x);
        tag.putDouble("y", home.y);
        tag.putDouble("z", home.z);
        tag.putFloat("yaw", yaw);
        return tag;
    }
}
