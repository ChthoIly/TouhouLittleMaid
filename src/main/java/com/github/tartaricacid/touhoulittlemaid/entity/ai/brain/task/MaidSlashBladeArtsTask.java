package com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.task;

import com.github.tartaricacid.touhoulittlemaid.compat.slashblade.SlashBladeCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public class MaidSlashBladeArtsTask {
    private static final double MAX_RANGE = 16.0;

    /**
     * 在近战距离之外尝试释放拔刀剑的远程剑技（如次元斩、幻影剑气等）
     */
    public static OneShot<EntityMaid> create() {
        return BehaviorBuilder.create(context -> context.group(
                context.registered(MemoryModuleType.LOOK_TARGET),
                context.present(MemoryModuleType.ATTACK_TARGET),
                context.present(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES)
        ).apply(context, (lookTarget, attackTarget, nearestVisibleLivingEntities) -> (level, maid, gameTime) -> {
            LivingEntity target = context.get(attackTarget);
            if (maid.isWithinMeleeAttackRange(target)
                    || !maid.closerThan(target, MAX_RANGE)
                    || !context.get(nearestVisibleLivingEntities).contains(target)
                    || !SlashBladeCompat.hasRangedSlashArts(maid)) {
                return false;
            }
            lookTarget.set(new EntityTracker(target, true));
            maid.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
            if (SlashBladeCompat.tryRangedSlashArts(maid, target)) {
                maid.swing(InteractionHand.MAIN_HAND);
                return true;
            }
            return false;
        }));
    }
}
