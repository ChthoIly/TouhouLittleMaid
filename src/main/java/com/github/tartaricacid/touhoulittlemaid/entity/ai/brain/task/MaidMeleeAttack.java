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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ProjectileWeaponItem;

public class MaidMeleeAttack {
    /**
     * 修改原版的近战攻击，将冷却时间修改为 Attribute
     */
    public static OneShot<EntityMaid> create(int cooldownBetweenAttacks) {
        return BehaviorBuilder.create((context) -> context.group(
                context.registered(MemoryModuleType.LOOK_TARGET),
                context.present(MemoryModuleType.ATTACK_TARGET),
                context.absent(MemoryModuleType.ATTACK_COOLING_DOWN),
                context.present(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES)
        ).apply(context, (lookTarget,
                          attackTarget,
                          attackCoolingDown,
                          nearestVisibleLivingEntities
        ) -> (level, maid, gameTime) -> {
            LivingEntity target = context.get(attackTarget);
            if (!isHoldingUsableProjectileWeapon(maid)
                && maid.isWithinMeleeAttackRange(target)
                && context.get(nearestVisibleLivingEntities).contains(target)
            ) {
                if (SlashBladeCompat.isComboLocked(maid)) {
                    return false;
                }
                lookTarget.set(new EntityTracker(target, true));
                SlashBladeCompat.SlashBladeAttackResult slashBladeResult = SlashBladeCompat.tryComboAttack(maid, target);
                switch (slashBladeResult) {
                    case CANCELLED -> {
                    }
                    case COMBO_NATIVE_HIT -> {
                        maid.swing(InteractionHand.MAIN_HAND);
                        maid.doSlashBladePostAttack(target, true);
                    }
                    case SLASH_ARTS -> {
                        maid.swing(InteractionHand.MAIN_HAND);
                        maid.doSlashBladePostAttack(target, false);
                    }
                    case COMBO_FALLBACK_HURT, NONE -> {
                        maid.swing(InteractionHand.MAIN_HAND);
                        maid.doHurtTarget(target);
                    }
                }
                double attackSpeed = maid.getAttributeValue(Attributes.ATTACK_SPEED);
                long cooldown = attackSpeed > 0 ? (long) (cooldownBetweenAttacks / attackSpeed) : cooldownBetweenAttacks;
                if (slashBladeResult.isTriggered()) {
                    cooldown = SlashBladeCompat.getComboAttackCooldown(maid, cooldown);
                }
                attackCoolingDown.setWithExpiry(true, cooldown);
                return true;
            } else {
                return false;
            }
        }));
    }

    private static boolean isHoldingUsableProjectileWeapon(EntityMaid maid) {
        return maid.isHolding((itemStack) -> {
            Item item = itemStack.getItem();
            return item instanceof ProjectileWeaponItem projectile && maid.canFireProjectileWeapon(projectile);
        });
    }
}
