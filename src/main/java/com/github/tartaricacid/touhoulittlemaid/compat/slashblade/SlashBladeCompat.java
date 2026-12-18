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

    public enum SlashBladeAttackResult {
        NONE,
        COMBO,
        SLASH_ARTS;

        public boolean isTriggered() {
            return this != NONE;
        }
    }

    public static boolean isSlashBladeLoaded() {
        return LOADED;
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
        return LOADED && SlashBladeInnerCompat.isComboLocked(maid);
    }

    public static SlashBladeAttackResult tryComboAttack(EntityMaid maid, LivingEntity target) {
        if (LOADED) {
            return SlashBladeInnerCompat.tryComboAttack(maid, target);
        }
        return SlashBladeAttackResult.NONE;
    }

    public static long getComboAttackCooldown(EntityMaid maid, long defaultCooldown) {
        if (LOADED) {
            return SlashBladeInnerCompat.getComboAttackCooldown(maid, defaultCooldown);
        }
        return defaultCooldown;
    }

    public static boolean tryRangedSlashArts(EntityMaid maid, LivingEntity target) {
        return LOADED && SlashBladeInnerCompat.tryRangedSlashArts(maid, target);
    }

    /**
     * 仅服务端每 tick 交给拔刀剑驱动；装了 True POWER of Maid 时它已在驱动，TLM 让路以免 tickAction 重复执行。
     * 无论由谁驱动状态机，都要继续把 TLM 本体直击的目标排除出原生剑气命中列表。
     */
    public static void tickSlashBlade(EntityMaid maid) {
        if (LOADED && !maid.level.isClientSide) {
            if (!TRUE_POWER_LOADED) {
                SlashBladeInnerCompat.tickSlashBlade(maid);
            }
            SlashBladeInnerCompat.excludeSlashBladeDirectHurtTarget(maid);
        }
    }
}
