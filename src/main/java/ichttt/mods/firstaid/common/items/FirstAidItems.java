package ichttt.mods.firstaid.common.items;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;

import cpw.mods.fml.common.registry.GameRegistry;

public class FirstAidItems {

    public static ItemHealing BANDAGE;
    public static ItemHealing PLASTER;
    public static ItemMorphine MORPHINE;

    public static void init() {
        BANDAGE = new ItemHealing("bandage");
        PLASTER = new ItemHealing("plaster");
        MORPHINE = new ItemMorphine();

        GameRegistry.registerItem(BANDAGE, "bandage");
        GameRegistry.registerItem(PLASTER, "plaster");
        GameRegistry.registerItem(MORPHINE, "morphine");
    }

    public static void registerRecipes() {
        GameRegistry.addShapelessRecipe(
            new ItemStack(MORPHINE),
            new ItemStack(Items.glass_bottle),
            new ItemStack(Items.fermented_spider_eye),
            new ItemStack(Items.fermented_spider_eye));

        GameRegistry.addRecipe(
            new ShapedOreRecipe(
                new ItemStack(BANDAGE),
                "S S",
                "WWW",
                "S S",
                'W',
                new ItemStack(Blocks.wool, 1, OreDictionary.WILDCARD_VALUE),
                'S',
                Items.string));

        GameRegistry.addRecipe(
            new ShapedOreRecipe(
                new ItemStack(PLASTER),
                "SS",
                "WW",
                'W',
                new ItemStack(Blocks.wool, 1, OreDictionary.WILDCARD_VALUE),
                'S',
                Items.string));
    }

    public static void registerLoot() {
        addChestLoot(ChestGenHooks.BONUS_CHEST, 8, 16, 4);
        addChestLoot(ChestGenHooks.STRONGHOLD_CORRIDOR, 20, 24, 8);
        addChestLoot(ChestGenHooks.STRONGHOLD_CROSSING, 20, 24, 8);
        addChestLoot(ChestGenHooks.MINESHAFT_CORRIDOR, 20, 24, 8);
    }

    private static void addChestLoot(String category, int bandageWeight, int plasterWeight, int morphineWeight) {
        ChestGenHooks.addItem(category, new WeightedRandomChestContent(new ItemStack(BANDAGE), 1, 3, bandageWeight));
        ChestGenHooks.addItem(category, new WeightedRandomChestContent(new ItemStack(PLASTER), 1, 5, plasterWeight));
        ChestGenHooks.addItem(category, new WeightedRandomChestContent(new ItemStack(MORPHINE), 1, 2, morphineWeight));
    }
}
