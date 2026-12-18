package com.github.tartaricacid.touhoulittlemaid.compat.slashblade;

import com.github.tartaricacid.touhoulittlemaid.config.subconfig.MaidConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskFeedAnimal;
import mods.flammpfeil.slashblade.capability.slashblade.CapabilitySlashBlade;
import mods.flammpfeil.slashblade.capability.slashblade.ISlashBladeState;
import mods.flammpfeil.slashblade.entity.EntitySlashEffect;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import mods.flammpfeil.slashblade.item.SwordType;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import mods.flammpfeil.slashblade.registry.SlashArtsRegistry;
import mods.flammpfeil.slashblade.registry.combo.ComboState;
import mods.flammpfeil.slashblade.slasharts.SlashArts;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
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
            return isUninterruptibleCombo(maid, state, current, combo, next);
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

            if (isUninterruptibleCombo(maid, state, current, combo, next)) {
                return SlashBladeCompat.SlashBladeAttackResult.NONE;
            }

            ResourceLocation sa = resolveCastableSlashArts(maid, stack, state, current, combo, next, false);
            if (sa != null) {
                executeSlashArts(maid, target, stack, state, sa);
                return SlashBladeCompat.SlashBladeAttackResult.SLASH_ARTS;
            }

            boolean shouldStartNewCombo = current.equals(none) || combo == null || combo.getLoop()
                    || state.getElapsedTime(maid) >= MAX_LOCK_GUARD_TICKS;
            if (!shouldStartNewCombo && (next == null || next.equals(none) || next.equals(current))) {
                return SlashBladeCompat.SlashBladeAttackResult.NONE;
            }

            updateTargetEntityId(state, target);
            // 普通连招的伤害由 TLM 的 doHurtTarget 结算（保留附魔与女仆钩子）；
            // 把主目标记下来，随后新生成的原生剑气会将其加入 alreadyHits，避免重复伤害。
            maid.setSlashBladeDirectHurtTargetId(target.getId());
            if (shouldStartNewCombo) {
                state.updateComboSeq(maid, resolveStartCombo(maid, state));
            } else {
                state.progressCombo(maid);
            }
            // updateComboSeq/progressCombo 的 clickAction 已同步生成剑气，先立即标记一次，
            // 不依赖本 tick 末尾的兜底扫描。
            excludeSlashBladeDirectHurtTarget(maid);
            return SlashBladeCompat.SlashBladeAttackResult.COMBO;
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
            ResourceLocation sa = resolveCastableSlashArts(maid, stack, state, current, combo, next, true);
            if (sa == null) {
                return false;
            }
            executeSlashArts(maid, target, stack, state, sa);
            return true;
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

    /**
     * 将当前由 TLM 本体直击结算的连招目标加入原生剑气的排除列表。
     * 只处理 TLM 下一次普通连招开始后新生成的 {@link EntitySlashEffect}；剑气持续多 tick，
     * 新剑气在造成首次伤害前就会被标记，因此不会与 doHurtTarget 重复扣除生命值。
     */
    static void excludeSlashBladeDirectHurtTarget(EntityMaid maid) {
        int targetId = maid.getSlashBladeDirectHurtTargetId();
        if (targetId < 0) {
            return;
        }
        ItemStack stack = maid.getMainHandItem();
        if (!(stack.getItem() instanceof ItemSlashBlade)) {
            maid.setSlashBladeDirectHurtTargetId(-1);
            return;
        }
        boolean comboActive = stack.getCapability(CapabilitySlashBlade.BLADESTATE).map(state -> {
            ResourceLocation current = state.getComboSeq();
            if (ComboStateRegistry.NONE.getId().equals(current)) {
                return false;
            }
            ComboState combo = ComboStateRegistry.REGISTRY.get().getValue(current);
            return combo != null && combo.getPriority() >= 100;
        }).orElse(false);
        if (!comboActive) {
            maid.setSlashBladeDirectHurtTargetId(-1);
            return;
        }
        Entity targetEntity = maid.level().getEntity(targetId);
        if (!(targetEntity instanceof LivingEntity target) || !target.isAlive()) {
            maid.setSlashBladeDirectHurtTargetId(-1);
            return;
        }
        for (EntitySlashEffect effect : maid.level().getEntitiesOfClass(EntitySlashEffect.class,
                maid.getBoundingBox().inflate(6.0D), effect -> effect.getOwner() == maid)) {
            if (!effect.getAlreadyHits().contains(target)) {
                effect.getAlreadyHits().add(target);
            }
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

    /**
     * 判断当前招式是否处于不可被普通起手打断的阶段：
     * 除前摇自环（next == current）外，终结技后半段与 *_END 纳刀收招段（current != NONE 且 next == NONE）同样锁定，
     * 等待其原生 timeout 自然完成收刀回到 NONE，避免 A4、C 等长终结技被提前腰斩重置
     */
    private static boolean isUninterruptibleCombo(EntityMaid maid, ISlashBladeState state,
                                                  ResourceLocation current, @Nullable ComboState combo,
                                                  @Nullable ResourceLocation next) {
        ResourceLocation none = ComboStateRegistry.NONE.getId();
        if (none.equals(current) || combo == null || combo.getLoop()) {
            return false;
        }
        return (next == null || next.equals(none) || next.equals(current))
                && state.getElapsedTime(maid) < MAX_LOCK_GUARD_TICKS;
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
                && maid.getSlashBladeArtsCooldown() <= 0;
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
        if (isUninterruptibleCombo(maid, state, current, currentCombo, next)) {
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

    private static void executeSlashArts(EntityMaid maid, LivingEntity target, ItemStack stack,
                                         ISlashBladeState state, ResourceLocation sa) {
        // 先把本 tick 更早生成、尚未扫描的普通连招剑气补标为目标排除，
        // 再清除普通连招标记，避免 TPM 提前驱动 inventoryTick 时漏掉这些剑气。
        excludeSlashBladeDirectHurtTarget(maid);
        // 剑技由原生伤害结算；清除普通连招的直击目标，避免把剑技自身也排除掉。
        maid.setSlashBladeDirectHurtTargetId(-1);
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
        maid.setSlashBladeArtsCooldown(MaidConfig.MAID_SLASH_BLADE_ARTS_COOLDOWN.get());
    }
}
