package com.github.tartaricacid.touhoulittlemaid.compat.slashblade;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

public class SlashBladeCompat {
    static final String SLASH_BLADE = "slashblade";
    private static final boolean LOADED = ModList.get() != null && ModList.get().isLoaded(SLASH_BLADE);

    public static boolean isSlashBladeLoaded() {
        return LOADED;
    }

    public static boolean isSlashBladeItem(ItemStack stack) {
        return LOADED && SlashBladeInnerCompat.isSlashBladeItem(stack);
    }

    public static boolean isAttackingWithSlashBlade(EntityMaid maid, ItemStack stack) {
        return LOADED && SlashBladeInnerCompat.isAttackingWithSlashBlade(maid, stack);
    }

    public static void swingSlashBlade(EntityMaid maid, ItemStack itemInHand) {
        if (LOADED) {
            SlashBladeInnerCompat.swingSlashBlade(maid, itemInHand);
        }
    }

    public static void tickSlashBlade(EntityMaid maid) {
        if (LOADED) {
            SlashBladeInnerCompat.tickSlashBlade(maid);
        }
    }
}
