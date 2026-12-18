package com.github.tartaricacid.touhoulittlemaid.compat.slashblade;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskAttack;
import com.mojang.datafixers.util.Pair;
import mods.flammpfeil.slashblade.capability.slashblade.CapabilitySlashBlade;
import mods.flammpfeil.slashblade.capability.slashblade.ISlashBladeState;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import mods.flammpfeil.slashblade.registry.combo.ComboState;
import mods.flammpfeil.slashblade.util.AttackManager;
import mods.flammpfeil.slashblade.util.KnockBacks;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class SlashBladeInnerCompat {
    /**
     * 联机时客户端时钟可能略微落后服务端几 tick，超过该阈值才视作异常时间戳（如跨存档 NBT）并复位
     */
    private static final long FUTURE_TIMESTAMP_RESET_TICKS = 20;

    private SlashBladeInnerCompat() {
    }

    static boolean isSlashBladeItem(ItemStack stack) {
        return stack.getItem() instanceof ItemSlashBlade;
    }

    static boolean isAttackingWithSlashBlade(EntityMaid maid, ItemStack stack) {
        return isSlashBladeItem(stack) && maid.getTask().getUid().equals(TaskAttack.UID);
    }

    static void swingSlashBlade(EntityMaid maid, ItemStack itemInHand) {
        if (!(maid.level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!isAttackingWithSlashBlade(maid, itemInHand)) {
            return;
        }
        int roll = maid.getRandom().nextInt(60) - 30;
        AttackManager.doSlash(maid, roll, Vec3.ZERO, false, false, 1.0, KnockBacks.smash);
        long gameTime = serverLevel.getGameTime();
        itemInHand.getCapability(CapabilitySlashBlade.BLADESTATE).ifPresent(bladeState -> {
            // 仅写入连招状态，不执行连招本身的逻辑；YSM 等模组会依据它来播放对应的拔刀剑动画
            bladeState.setComboSeq(nextCombo(bladeState));
            bladeState.setLastActionTime(gameTime);
            if (itemInHand == maid.getMainHandItem()) {
                syncMainHand(maid, serverLevel, itemInHand);
            }
        });
    }

    /**
     * 连段中再次挥刀则推进到下一段，连段结束后从第一段重新开始
     */
    private static ResourceLocation nextCombo(ISlashBladeState bladeState) {
        ResourceLocation current = bladeState.getComboSeq();
        if (SlashBladeCompat.SLASH_BLADE.equals(current.getNamespace())) {
            // 连招超时后会进入 combo_a1_end 之类的收招状态，同样视为该段
            String path = current.getPath();
            if (path.startsWith(ComboStateRegistry.COMBO_A1.getId().getPath())) {
                return ComboStateRegistry.COMBO_A2.getId();
            }
            if (path.startsWith(ComboStateRegistry.COMBO_A2.getId().getPath())) {
                return ComboStateRegistry.COMBO_A3.getId();
            }
        }
        return ComboStateRegistry.COMBO_A1.getId();
    }

    /**
     * 拔刀剑只会为玩家推进连招的超时状态，女仆需要自行推进：
     * 否则连招状态超时后既不会进入收招状态，也不会回到待机状态
     */
    static void tickSlashBlade(EntityMaid maid) {
        ItemStack stack = maid.getMainHandItem();
        if (!isSlashBladeItem(stack)) {
            return;
        }
        long gameTime = maid.level.getGameTime();
        stack.getCapability(CapabilitySlashBlade.BLADESTATE).ifPresent(bladeState -> {
            ResourceLocation current = bladeState.getComboSeq();
            if (ComboStateRegistry.NONE.getId().equals(current)) {
                return;
            }
            long elapsedTicks = gameTime - bladeState.getLastActionTime();
            if (elapsedTicks < 0) {
                if (-elapsedTicks > FUTURE_TIMESTAMP_RESET_TICKS) {
                    resetCombo(maid, stack, bladeState, gameTime);
                }
                return;
            }
            ComboState comboState = ComboStateRegistry.REGISTRY.get().getValue(current);
            if (comboState == null) {
                resetCombo(maid, stack, bladeState, gameTime);
                return;
            }
            if (elapsedTicks * 50 <= comboState.getTimeoutMS()) {
                return;
            }
            ResourceLocation next = comboState.getNextOfTimeout(maid);
            if (next == null || next.equals(current)) {
                return;
            }
            bladeState.setComboSeq(next);
            bladeState.setLastActionTime(gameTime);
            if (maid.level instanceof ServerLevel serverLevel) {
                syncMainHand(maid, serverLevel, stack);
            }
        });
    }

    private static void resetCombo(EntityMaid maid, ItemStack stack, ISlashBladeState bladeState, long gameTime) {
        bladeState.setComboSeq(ComboStateRegistry.NONE.getId());
        bladeState.setLastActionTime(gameTime);
        if (maid.level instanceof ServerLevel serverLevel) {
            syncMainHand(maid, serverLevel, stack);
        }
    }

    /**
     * 连招状态存放在物品的 Capability 中，它的变化不会触发原版的装备同步，
     * 拔刀剑也只会为玩家背包内的刀同步状态。故女仆需要在状态变化时主动同步，客户端才能据此播放动画
     */
    private static void syncMainHand(EntityMaid maid, ServerLevel level, ItemStack stack) {
        var packet = new ClientboundSetEquipmentPacket(maid.getId(), List.of(Pair.of(EquipmentSlot.MAINHAND, stack.copy())));
        level.getChunkSource().broadcast(maid, packet);
    }

    /**
     * 是否处于出招状态（收招、待机状态不算）
     */
    static boolean isSlashing(ISlashBladeState bladeState) {
        ResourceLocation current = bladeState.getComboSeq();
        return !ComboStateRegistry.NONE.getId().equals(current) && !current.getPath().contains("_end");
    }
}
