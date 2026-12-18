package com.github.tartaricacid.touhoulittlemaid.compat.slashblade;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

public class SlashBladeCompat {
    private static final String SLASH_BLADE = "slashblade";
    private static final String TRUE_POWER_OF_MAID = "true_power_of_maid";
    private static final boolean LOADED = ModList.get() != null && ModList.get().isLoaded(SLASH_BLADE);
    private static final boolean TRUE_POWER_LOADED = ModList.get() != null && ModList.get().isLoaded(TRUE_POWER_OF_MAID);

    public static boolean isSlashBladeLoaded() {
        return LOADED;
    }

    public static boolean isTruePowerOfMaidLoaded() {
        return TRUE_POWER_LOADED;
    }

    public static boolean isSlashBladeItem(ItemStack stack) {
        return LOADED && SlashBladeInnerCompat.isSlashBladeItem(stack);
    }

    /**
     * 保留公开方法签名以兼容第三方附属（如 True POWER of Maid 的 Mixin 目标），
     * 实际出招已迁移至 {@link #tryComboAttack(EntityMaid, LivingEntity)}。
     */
    public static void swingSlashBlade(EntityMaid maid, ItemStack itemInHand) {
    }

    public static boolean isComboLocked(EntityMaid maid) {
        return LOADED && !TRUE_POWER_LOADED && SlashBladeInnerCompat.isComboLocked(maid);
    }

    public static boolean tryComboAttack(EntityMaid maid, LivingEntity target) {
        return LOADED && !TRUE_POWER_LOADED && SlashBladeInnerCompat.tryComboAttack(maid, target);
    }

    public static long getComboAttackCooldown(EntityMaid maid, long defaultCooldown) {
        if (LOADED && !TRUE_POWER_LOADED) {
            return SlashBladeInnerCompat.getComboAttackCooldown(maid, defaultCooldown);
        }
        return defaultCooldown;
    }

    public static boolean hasRangedSlashArts(EntityMaid maid) {
        return LOADED && !TRUE_POWER_LOADED && SlashBladeInnerCompat.hasRangedSlashArts(maid);
    }

    public static boolean tryRangedSlashArts(EntityMaid maid, LivingEntity target) {
        return LOADED && !TRUE_POWER_LOADED && SlashBladeInnerCompat.tryRangedSlashArts(maid, target);
    }

    public static void tickSlashBlade(EntityMaid maid) {
        if (LOADED && !TRUE_POWER_LOADED && !maid.level.isClientSide) {
            SlashBladeInnerCompat.tickSlashBlade(maid);
        }
    }
}
