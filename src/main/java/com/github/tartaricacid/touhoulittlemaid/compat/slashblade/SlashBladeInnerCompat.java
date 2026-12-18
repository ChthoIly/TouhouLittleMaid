package com.github.tartaricacid.touhoulittlemaid.compat.slashblade;

import com.github.tartaricacid.touhoulittlemaid.config.subconfig.MaidConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskFeedAnimal;
import mods.flammpfeil.slashblade.capability.slashblade.CapabilitySlashBlade;
import mods.flammpfeil.slashblade.capability.slashblade.ISlashBladeState;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import mods.flammpfeil.slashblade.item.SwordType;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import mods.flammpfeil.slashblade.registry.SlashArtsRegistry;
import mods.flammpfeil.slashblade.registry.combo.ComboState;
import mods.flammpfeil.slashblade.slasharts.SlashArts;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

final class SlashBladeInnerCompat {
    /**
     * 连段中短招式的超时阈值（毫秒）：A1(300ms)、A2(500ms)、A3(600ms)、B1(666ms) 等落在此范围内，
     * 终结技（如 A4 2533ms、C 1966ms）与剑技（priority < 100）保持默认冷却
     */
    private static final int MAX_CHAIN_COMBO_TIMEOUT_MS = 700;
    private static final long MIN_CHAIN_COOLDOWN_TICKS = 7L;
    /**
     * 防止第三方异常循环 ComboState 永久锁死女仆攻击
     */
    private static final long MAX_LOCK_GUARD_TICKS = 100L;

    private static final Set<ResourceLocation> RANGED_SLASH_ARTS = Set.of(
            SlashArtsRegistry.JUDGEMENT_CUT.getId(),
            SlashArtsRegistry.DRIVE_VERTICAL.getId(),
            SlashArtsRegistry.DRIVE_HORIZONTAL.getId(),
            SlashArtsRegistry.WAVE_EDGE.getId()
    );

    private SlashBladeInnerCompat() {
    }

    static boolean isSlashBladeItem(ItemStack stack) {
        return stack.getItem() instanceof ItemSlashBlade;
    }

    private static boolean canUseComboTask(EntityMaid maid) {
        return !TaskFeedAnimal.UID.equals(maid.getTask().getUid());
    }

    static boolean isComboLocked(EntityMaid maid) {
        if (!(maid.level instanceof ServerLevel) || !canUseComboTask(maid)) {
            return false;
        }
        ItemStack stack = maid.getMainHandItem();
        if (!(stack.getItem() instanceof ItemSlashBlade)) {
            return false;
        }
        return stack.getCapability(CapabilitySlashBlade.BLADESTATE).map(state -> {
            ResourceLocation none = ComboStateRegistry.NONE.getId();
            ResourceLocation current = state.resolvCurrentComboState(maid);
            if (current.equals(none)) {
                return false;
            }
            ComboState combo = ComboStateRegistry.REGISTRY.get().getValue(current);
            if (combo == null || combo.getLoop()) {
                return false;
            }
            ResourceLocation next = combo.getNext(maid);
            return next != null && next.equals(current) && state.getElapsedTime(maid) < MAX_LOCK_GUARD_TICKS;
        }).orElse(false);
    }

    static boolean tryComboAttack(EntityMaid maid, LivingEntity target) {
        if (!(maid.level instanceof ServerLevel) || !canUseComboTask(maid)) {
            return false;
        }
        ItemStack stack = maid.getMainHandItem();
        if (!(stack.getItem() instanceof ItemSlashBlade)) {
            return false;
        }
        return stack.getCapability(CapabilitySlashBlade.BLADESTATE).map(state -> {
            state.setTargetEntityId(target);
            ResourceLocation none = ComboStateRegistry.NONE.getId();
            ResourceLocation current = state.resolvCurrentComboState(maid);
            ComboState combo = ComboStateRegistry.REGISTRY.get().getValue(current);
            ResourceLocation next = combo == null ? none : combo.getNext(maid);

            if (tryTriggerSlashArts(maid, stack, state, current, combo, next, false)) {
                return true;
            }

            if (current.equals(none) || next == null || next.equals(none)
                    || (next.equals(current) && state.getElapsedTime(maid) >= MAX_LOCK_GUARD_TICKS)) {
                state.updateComboSeq(maid, resolveStartCombo(maid, state));
            } else if (!next.equals(current)) {
                state.progressCombo(maid);
            }
            return true;
        }).orElse(false);
    }

    static long getComboAttackCooldown(EntityMaid maid, long defaultCooldown) {
        ItemStack stack = maid.getMainHandItem();
        if (!(stack.getItem() instanceof ItemSlashBlade)) {
            return defaultCooldown;
        }
        return stack.getCapability(CapabilitySlashBlade.BLADESTATE).map(state -> {
            ResourceLocation current = state.getComboSeq();
            if (ComboStateRegistry.NONE.getId().equals(current)) {
                return defaultCooldown;
            }
            ComboState combo = ComboStateRegistry.REGISTRY.get().getValue(current);
            if (combo == null || combo.getPriority() < 100) {
                return defaultCooldown;
            }
            int timeoutMs = combo.getTimeoutMS();
            if (timeoutMs <= 0 || timeoutMs > MAX_CHAIN_COMBO_TIMEOUT_MS) {
                return defaultCooldown;
            }
            long timeoutTicks = timeoutMs / 50L;
            long chainCooldown = Math.max(MIN_CHAIN_COOLDOWN_TICKS, timeoutTicks - 2L);
            return Math.min(defaultCooldown, chainCooldown);
        }).orElse(defaultCooldown);
    }

    static boolean hasRangedSlashArts(EntityMaid maid) {
        if (!(maid.level instanceof ServerLevel) || !canUseComboTask(maid) || !isSlashArtsReady(maid)) {
            return false;
        }
        ItemStack stack = maid.getMainHandItem();
        if (!(stack.getItem() instanceof ItemSlashBlade)) {
            return false;
        }
        return stack.getCapability(CapabilitySlashBlade.BLADESTATE).map(state -> {
            if (!canCastSlashArts(maid, stack, state) || !isRangedSlashArts(state)) {
                return false;
            }
            ResourceLocation none = ComboStateRegistry.NONE.getId();
            ResourceLocation current = state.resolvCurrentComboState(maid);
            ComboState combo = ComboStateRegistry.REGISTRY.get().getValue(current);
            ResourceLocation next = combo == null ? none : combo.getNext(maid);
            return current.equals(none) || next == null || !next.equals(current);
        }).orElse(false);
    }

    static boolean tryRangedSlashArts(EntityMaid maid, LivingEntity target) {
        if (!(maid.level instanceof ServerLevel) || !canUseComboTask(maid) || !isSlashArtsReady(maid)) {
            return false;
        }
        ItemStack stack = maid.getMainHandItem();
        if (!(stack.getItem() instanceof ItemSlashBlade)) {
            return false;
        }
        return stack.getCapability(CapabilitySlashBlade.BLADESTATE).map(state -> {
            state.setTargetEntityId(target);
            ResourceLocation none = ComboStateRegistry.NONE.getId();
            ResourceLocation current = state.resolvCurrentComboState(maid);
            ComboState combo = ComboStateRegistry.REGISTRY.get().getValue(current);
            ResourceLocation next = combo == null ? none : combo.getNext(maid);
            return tryTriggerSlashArts(maid, stack, state, current, combo, next, true);
        }).orElse(false);
    }

    static void tickSlashBlade(EntityMaid maid) {
        if (!maid.isAlive()) {
            return;
        }
        ItemStack stack = maid.getMainHandItem();
        if (stack.getItem() instanceof ItemSlashBlade) {
            stack.inventoryTick(maid.level, maid, 0, true);
        }
    }

    private static ResourceLocation resolveStartCombo(EntityMaid maid, ISlashBladeState state) {
        ResourceLocation none = ComboStateRegistry.NONE.getId();
        ResourceLocation rootId = state.getComboRoot();
        if (rootId != null && !rootId.equals(ComboStateRegistry.STANDBY.getId())) {
            ComboState root = ComboStateRegistry.REGISTRY.get().getValue(rootId);
            if (root != null) {
                ResourceLocation rootNext = root.getNext(maid);
                if (rootNext != null && !rootNext.equals(none)) {
                    return rootNext;
                }
            }
        }
        return ComboStateRegistry.COMBO_A1.getId();
    }

    private static boolean isSlashArtsReady(EntityMaid maid) {
        return MaidConfig.ENABLE_MAID_SLASH_BLADE_ARTS.get()
                && maid.level.getGameTime() >= maid.getSlashBladeArtsCooldownEndTick();
    }

    private static boolean canCastSlashArts(EntityMaid maid, ItemStack stack, ISlashBladeState state) {
        if (!isSlashArtsReady(maid)) {
            return false;
        }
        if (state.isBroken() || state.isSealed()) {
            return false;
        }
        return SwordType.from(stack).contains(SwordType.ENCHANTED);
    }

    private static boolean isRangedSlashArts(ISlashBladeState state) {
        ResourceLocation key = SlashArts.getRegistryKey(state.getSlashArts());
        return key != null && RANGED_SLASH_ARTS.contains(key);
    }

    private static boolean tryTriggerSlashArts(EntityMaid maid, ItemStack stack, ISlashBladeState state,
                                               ResourceLocation current, ComboState currentCombo,
                                               ResourceLocation next, boolean rangedOnly) {
        if (!canCastSlashArts(maid, stack, state)) {
            return false;
        }
        if (rangedOnly && !isRangedSlashArts(state)) {
            return false;
        }
        ResourceLocation none = ComboStateRegistry.NONE.getId();
        if (!current.equals(none) && next != null && next.equals(current)) {
            return false;
        }
        SlashArts slashArts = state.getSlashArts();
        ResourceLocation sa = slashArts.doArts(SlashArts.ArtsType.Success, maid);
        if (sa == null || sa.equals(none) || sa.equals(current)) {
            return false;
        }
        ComboState saCombo = ComboStateRegistry.REGISTRY.get().getValue(sa);
        if (saCombo == null) {
            return false;
        }
        if (currentCombo != null && !current.equals(none) && currentCombo.getPriority() <= saCombo.getPriority()) {
            return false;
        }

        state.updateComboSeq(maid, sa);
        int cost = slashArts.getProudSoulCost();
        if (state.getProudSoulCount() >= cost) {
            state.setProudSoulCount(state.getProudSoulCount() - cost);
        } else {
            stack.hurtAndBreak(1, maid, ItemSlashBlade.getOnBroken(stack));
        }
        maid.setSlashBladeArtsCooldownEndTick(maid.level.getGameTime() + MaidConfig.MAID_SLASH_BLADE_ARTS_COOLDOWN.get());
        return true;
    }
}
