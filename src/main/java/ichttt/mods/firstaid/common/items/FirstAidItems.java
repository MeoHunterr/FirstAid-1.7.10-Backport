package ichttt.mods.firstaid.common.items;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;

import cpw.mods.fml.common.registry.GameRegistry;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.item.ItemHealing;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.PartHealer;

public class FirstAidItems {

    public static ItemHealing BANDAGE;
    public static ItemHealing PLASTER;
    public static ItemMorphine MORPHINE;

    public static void init() {
        BANDAGE = new DefaultItemHealing(
            "bandage",
            stack -> new PartHealer(
                getInternalHealing().bandage.secondsPerHeal * 20,
                getInternalHealing().bandage.totalHeals,
                stack),
            stack -> Integer.valueOf(getInternalHealing().bandage.applyTime));
        PLASTER = new DefaultItemHealing(
            "plaster",
            stack -> new PartHealer(
                getInternalHealing().plaster.secondsPerHeal * 20,
                getInternalHealing().plaster.totalHeals,
                stack),
            stack -> Integer.valueOf(getInternalHealing().plaster.applyTime));
        MORPHINE = new ItemMorphine();

        GameRegistry.registerItem(BANDAGE, "bandage");
        GameRegistry.registerItem(PLASTER, "plaster");
        GameRegistry.registerItem(MORPHINE, "morphine");
    }

    private static FirstAidConfig.InternalHealing getInternalHealing() {
        return FirstAid.activeInternalHealingConfig != null ? FirstAid.activeInternalHealingConfig
            : FirstAidConfig.internalHealing;
    }

    public static void registerRecipes() {
        // 1.7.10 invariant: always use vanilla Items.string (not oreDict "string") + wildcard wool
        ItemStack anyWool = new ItemStack(Blocks.wool, 1, OreDictionary.WILDCARD_VALUE);

        // Bandage: S S / WWW / S S
        GameRegistry.addRecipe(
            new ShapedOreRecipe(new ItemStack(BANDAGE, 1), "S S", "WWW", "S S", 'S', Items.string, 'W', anyWool));

        // Plaster: SS / WW
        GameRegistry
            .addRecipe(new ShapedOreRecipe(new ItemStack(PLASTER, 1), "SS", "WW", 'S', Items.string, 'W', anyWool));

        // Morphine: shapeless glass_bottle + 2x fermented_spider_eye
        GameRegistry.addShapelessRecipe(
            new ItemStack(MORPHINE, 1),
            Items.glass_bottle,
            Items.fermented_spider_eye,
            Items.fermented_spider_eye);
    }

    public static void registerDungeonLoot() {
        // Bonus chest (matches ref1.12.2/EventHandler.java:217-220 and v1.0.0)
        ChestGenHooks.addItem(ChestGenHooks.BONUS_CHEST, new WeightedRandomChestContent(BANDAGE, 0, 1, 3, 8));
        ChestGenHooks.addItem(ChestGenHooks.BONUS_CHEST, new WeightedRandomChestContent(PLASTER, 0, 1, 5, 16));
        ChestGenHooks.addItem(ChestGenHooks.BONUS_CHEST, new WeightedRandomChestContent(MORPHINE, 0, 1, 2, 4));

        // Stronghold corridor, stronghold crossing, mineshaft (matches ref1.12.2/EventHandler.java:221-226)
        String[] dungeonCategories = new String[] { ChestGenHooks.STRONGHOLD_CORRIDOR,
            ChestGenHooks.STRONGHOLD_CROSSING, ChestGenHooks.MINESHAFT_CORRIDOR };
        for (String category : dungeonCategories) {
            ChestGenHooks.addItem(category, new WeightedRandomChestContent(BANDAGE, 0, 1, 3, 20));
            ChestGenHooks.addItem(category, new WeightedRandomChestContent(PLASTER, 0, 1, 5, 24));
            ChestGenHooks.addItem(category, new WeightedRandomChestContent(MORPHINE, 0, 1, 2, 8));
        }
    }
}
