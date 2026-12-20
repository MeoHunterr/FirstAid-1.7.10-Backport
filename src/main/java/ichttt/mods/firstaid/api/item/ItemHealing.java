package ichttt.mods.firstaid.api.item;

import java.util.function.Function;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import ichttt.mods.firstaid.api.FirstAidRegistry;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;

/**
 * Base class for custom healing items. Automatically registers itself with {@link FirstAidRegistry}.
 */
public class ItemHealing extends Item {

    public ItemHealing(Function<ItemStack, AbstractPartHealer> healerFunction, Function<ItemStack, Integer> time) {
        if (HealingItemApiHelper.INSTANCE != null) {
            setCreativeTab(HealingItemApiHelper.INSTANCE.getFirstAidTab());
        }
        FirstAidRegistry registry = FirstAidRegistry.getImpl();
        if (registry != null) {
            registry.registerHealingType(this, healerFunction, time);
        }
    }

    @Nonnull
    @Override
    public ItemStack onItemRightClick(ItemStack itemStack, World world, EntityPlayer player) {
        if (HealingItemApiHelper.INSTANCE != null) {
            return HealingItemApiHelper.INSTANCE.onItemRightClick(this, itemStack, world, player);
        }
        return itemStack;
    }
}
