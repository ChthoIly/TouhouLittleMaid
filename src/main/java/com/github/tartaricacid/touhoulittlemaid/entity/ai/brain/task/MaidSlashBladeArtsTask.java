package com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.task;

import com.github.tartaricacid.touhoulittlemaid.compat.slashblade.SlashBladeCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public class MaidSlashBladeArtsTask {
    private static final double MAX_RANGE = 16.0;
    private static final int DEFAULT_COOLDOWN = 20;

    /**
     * 在近战距离之外尝试释放拔刀剑的远程剑技（如次元斩、幻影剑气等）
     */
    public static OneShot<EntityMaid> create() {
        return BehaviorBuilder.create(context -> context.group(
                context.registered(MemoryModuleType.LOOK_TARGET),
                context.present(MemoryModuleType.ATTACK_TARGET),
                context.absent(MemoryModuleType.ATTACK_COOLING_DOWN),
                context.present(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES)
        ).apply(context, (lookTarget, attackTarget, attackCoolingDown, nearestVisibleLivingEntities) -> (level, maid, gameTime) -> {
            LivingEntity target = context.get(attackTarget);
            if (maid.isUsingItem()
                    || maid.isWithinMeleeAttackRange(target)
                    || !maid.closerThan(target, MAX_RANGE)
                    || !context.get(nearestVisibleLivingEntities).contains(target)) {
                return false;
            }
            if (SlashBladeCompat.tryRangedSlashArts(maid, target)) {
                lookTarget.set(new EntityTracker(target, true));
                maid.swing(InteractionHand.MAIN_HAND);
                double attackSpeed = maid.getAttributeValue(Attributes.ATTACK_SPEED);
                long cooldown = attackSpeed > 0 ? (long) (DEFAULT_COOLDOWN / attackSpeed) : DEFAULT_COOLDOWN;
                cooldown = SlashBladeCompat.getComboAttackCooldown(maid, cooldown);
                attackCoolingDown.setWithExpiry(true, cooldown);
                return true;
            }
            return false;
        }));
    }
}
