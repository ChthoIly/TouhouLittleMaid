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
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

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
    /**
     * 异常时间戳（elapsed < 0）或长时间未 tick（如放回容器/区块卸载后重回主手）时的复位阈值，
     * 避免未来时间戳永久锁死及拔刀剑原生 resolvCurrentComboStateTicks 超长 while 循环卡顿
     */
    private static final long MAX_COMBO_STALE_TICKS = 200L;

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
            sanitizeComboState(maid, state);
            ResourceLocation current = state.resolvCurrentComboState(maid);
            if (ComboStateRegistry.NONE.getId().equals(current)) {
                return false;
            }
            ComboState combo = ComboStateRegistry.REGISTRY.get().getValue(current);
            ResourceLocation next = combo == null ? null : combo.getNext(maid);
            return isUninterruptibleSelfCombo(maid, state, current, combo, next);
        }).orElse(false);
    }

    static SlashBladeCompat.SlashBladeAttackResult tryComboAttack(EntityMaid maid, LivingEntity target) {
        if (!(maid.level instanceof ServerLevel) || !canUseComboTask(maid)) {
            return SlashBladeCompat.SlashBladeAttackResult.NONE;
        }
        ItemStack stack = maid.getMainHandItem();
        if (!(stack.getItem() instanceof ItemSlashBlade)) {
            return SlashBladeCompat.SlashBladeAttackResult.NONE;
        }
        return stack.getCapability(CapabilitySlashBlade.BLADESTATE).map(state -> {
            sanitizeComboState(maid, state);
            ResourceLocation none = ComboStateRegistry.NONE.getId();
            ResourceLocation current = state.resolvCurrentComboState(maid);
            ComboState combo = ComboStateRegistry.REGISTRY.get().getValue(current);
            ResourceLocation next = combo == null ? none : combo.getNext(maid);

            if (tryTriggerSlashArts(maid, target, stack, state, current, combo, next, false)) {
                return SlashBladeCompat.SlashBladeAttackResult.SLASH_ARTS;
            }

            if (current.equals(none) || combo == null || combo.getLoop() || next == null || next.equals(none)
                    || (next.equals(current) && state.getElapsedTime(maid) >= MAX_LOCK_GUARD_TICKS)) {
                updateTargetEntityId(state, target);
                state.updateComboSeq(maid, resolveStartCombo(maid, state));
                return SlashBladeCompat.SlashBladeAttackResult.COMBO;
            } else if (!next.equals(current)) {
                updateTargetEntityId(state, target);
                state.progressCombo(maid);
                return SlashBladeCompat.SlashBladeAttackResult.COMBO;
            }
            return SlashBladeCompat.SlashBladeAttackResult.NONE;
        }).orElse(SlashBladeCompat.SlashBladeAttackResult.NONE);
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
            sanitizeComboState(maid, state);
            ResourceLocation none = ComboStateRegistry.NONE.getId();
            ResourceLocation current = state.resolvCurrentComboState(maid);
            ComboState combo = ComboStateRegistry.REGISTRY.get().getValue(current);
            ResourceLocation next = combo == null ? none : combo.getNext(maid);
            return resolveCastableSlashArts(maid, stack, state, current, combo, next, true) != null;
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
            sanitizeComboState(maid, state);
            ResourceLocation none = ComboStateRegistry.NONE.getId();
            ResourceLocation current = state.resolvCurrentComboState(maid);
            ComboState combo = ComboStateRegistry.REGISTRY.get().getValue(current);
            ResourceLocation next = combo == null ? none : combo.getNext(maid);
            return tryTriggerSlashArts(maid, target, stack, state, current, combo, next, true);
        }).orElse(false);
    }

    static void tickSlashBlade(EntityMaid maid) {
        if (!maid.isAlive()) {
            return;
        }
        ItemStack stack = maid.getMainHandItem();
        if (stack.getItem() instanceof ItemSlashBlade) {
            stack.getCapability(CapabilitySlashBlade.BLADESTATE)
                    .ifPresent(state -> sanitizeComboState(maid, state));
            stack.inventoryTick(maid.level, maid, 0, true);
        }
    }

    private static void sanitizeComboState(EntityMaid maid, ISlashBladeState state) {
        long gameTime = maid.level.getGameTime();
        long elapsed = gameTime - state.getLastActionTime();
        ResourceLocation none = ComboStateRegistry.NONE.getId();
        if (!none.equals(state.getComboSeq())) {
            if (elapsed < 0 || elapsed > MAX_COMBO_STALE_TICKS) {
                state.setComboSeq(none);
                state.setLastActionTime(gameTime);
            }
        } else if (elapsed < 0) {
            state.setLastActionTime(gameTime);
        }
    }

    private static boolean isUninterruptibleSelfCombo(EntityMaid maid, ISlashBladeState state,
                                                      ResourceLocation current, @Nullable ComboState combo,
                                                      @Nullable ResourceLocation next) {
        if (ComboStateRegistry.NONE.getId().equals(current) || combo == null || combo.getLoop()) {
            return false;
        }
        return next != null && next.equals(current) && state.getElapsedTime(maid) < MAX_LOCK_GUARD_TICKS;
    }

    private static void updateTargetEntityId(ISlashBladeState state, LivingEntity target) {
        if (state.getTargetEntityId() != target.getId()) {
            state.setTargetEntityId(target);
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

    @Nullable
    private static ResourceLocation resolveCastableSlashArts(EntityMaid maid, ItemStack stack, ISlashBladeState state,
                                                             ResourceLocation current, @Nullable ComboState currentCombo,
                                                             @Nullable ResourceLocation next, boolean rangedOnly) {
        if (!canCastSlashArts(maid, stack, state)) {
            return null;
        }
        if (rangedOnly && !isRangedSlashArts(state)) {
            return null;
        }
        if (isUninterruptibleSelfCombo(maid, state, current, currentCombo, next)) {
            return null;
        }
        ResourceLocation none = ComboStateRegistry.NONE.getId();
        SlashArts slashArts = state.getSlashArts();
        ResourceLocation sa = slashArts.doArts(SlashArts.ArtsType.Success, maid);
        if (sa == null || sa.equals(none) || sa.equals(current)) {
            return null;
        }
        ComboState saCombo = ComboStateRegistry.REGISTRY.get().getValue(sa);
        if (saCombo == null) {
            return null;
        }
        if (currentCombo != null && !current.equals(none) && currentCombo.getPriority() <= saCombo.getPriority()) {
            return null;
        }
        return sa;
    }

    private static boolean tryTriggerSlashArts(EntityMaid maid, LivingEntity target, ItemStack stack, ISlashBladeState state,
                                               ResourceLocation current, @Nullable ComboState currentCombo,
                                               @Nullable ResourceLocation next, boolean rangedOnly) {
        ResourceLocation sa = resolveCastableSlashArts(maid, stack, state, current, currentCombo, next, rangedOnly);
        if (sa == null) {
            return false;
        }

        updateTargetEntityId(state, target);
        maid.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
        state.updateComboSeq(maid, sa);
        SlashArts slashArts = state.getSlashArts();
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
