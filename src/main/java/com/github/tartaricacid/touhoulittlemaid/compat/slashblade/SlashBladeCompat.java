package com.github.tartaricacid.touhoulittlemaid.compat.slashblade;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskAttack;
import mods.flammpfeil.slashblade.capability.slashblade.CapabilitySlashBlade;
import mods.flammpfeil.slashblade.capability.slashblade.ISlashBladeState;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import mods.flammpfeil.slashblade.util.AttackManager;
import mods.flammpfeil.slashblade.util.KnockBacks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

public class SlashBladeCompat {
    private static final String SLASH_BLADE = "slashblade";
    /**
     * 两次挥刀间隔不超过该 tick 数时，视为同一组连段
     */
    private static final long COMBO_CHAIN_TICKS = 40;

    public static boolean isSlashBladeLoaded() {
        return ModList.get().isLoaded(SLASH_BLADE);
    }

    public static boolean isSlashBladeItem(ItemStack stack) {
        return isSlashBladeLoaded() && stack.getItem() instanceof ItemSlashBlade;
    }

    public static void swingSlashBlade(EntityMaid maid, ItemStack itemInHand) {
        if (SlashBladeCompat.isSlashBladeItem(itemInHand) && maid.getTask().getUid().equals(TaskAttack.UID)) {
            int roll = maid.getRandom().nextInt(60) - 30;
            AttackManager.doSlash(maid, roll, Vec3.ZERO, false, false, 1.0, KnockBacks.smash);
            long gameTime = maid.level.getGameTime();
            itemInHand.getCapability(CapabilitySlashBlade.BLADESTATE).ifPresent(bladeState -> {
                // 仅写入连招状态，不执行连招本身的逻辑；YSM 等模组会依据它来播放对应的拔刀剑动画
                bladeState.setComboSeq(nextCombo(bladeState, gameTime));
                bladeState.setLastActionTime(gameTime);
            });
        }
    }

    /**
     * 在连段窗口内再次挥刀则推进到下一段，否则从第一段重新开始
     */
    private static ResourceLocation nextCombo(ISlashBladeState bladeState, long gameTime) {
        boolean inChain = gameTime - bladeState.getLastActionTime() <= COMBO_CHAIN_TICKS;
        if (inChain) {
            ResourceLocation current = bladeState.getComboSeq();
            if (ComboStateRegistry.COMBO_A1.getId().equals(current)) {
                return ComboStateRegistry.COMBO_A2.getId();
            }
            if (ComboStateRegistry.COMBO_A2.getId().equals(current)) {
                return ComboStateRegistry.COMBO_A3.getId();
            }
        }
        return ComboStateRegistry.COMBO_A1.getId();
    }
}
