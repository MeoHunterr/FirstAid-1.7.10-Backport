package ichttt.mods.firstaid.client.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Locale;
import java.util.Set;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Configuration;

import cpw.mods.fml.client.GuiModList;
import cpw.mods.fml.client.config.GuiConfig;
import cpw.mods.fml.client.config.GuiConfigEntries;
import cpw.mods.fml.client.config.IConfigElement;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.common.FirstAidConfig;

@SideOnly(Side.CLIENT)
public class GuiConfigScreen extends GuiConfig {

    private static final Set<String> ADVANCED_OPTIONS = new HashSet<String>(
        Arrays.asList(
            "debuffs",
            "enablesoundsystem",
            "otherregenmultiplier",
            "naturalregenmultiplier",
            "xoffset",
            "yoffset",
            "overrideresourcelocations",
            "overridemultipliers",
            "locationalarmor",
            "enchantmenthandling",
            "watchsethealth",
            "debug",
            "morphinepotionid",
            "enablelowhealthheartbeat",
            "enableeastereggs",
            "alpha",
            "armortooltipmode"));

    private final List<GuiConfigEntries.IConfigEntry> removedEntries = new ArrayList<GuiConfigEntries.IConfigEntry>();
    private static boolean isAdvanced = false;
    private GuiButton toggleButton;

    public GuiConfigScreen(GuiScreen parentScreen) {
        super(parentScreen, getConfigElements(), FirstAid.MODID, false, false, FirstAid.NAME);
    }

    public GuiConfigScreen(GuiScreen parentScreen, List<IConfigElement> configElements, String modID,
        boolean allRequireWorldRestart, boolean allRequireMcRestart, String title, String titleLine2) {
        super(parentScreen, configElements, modID, allRequireWorldRestart, allRequireMcRestart, title, titleLine2);
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static List<IConfigElement> getConfigElements() {
        List<IConfigElement> list = new ArrayList<IConfigElement>();
        Configuration cfg = FirstAidConfig.configuration;
        if (cfg == null) {
            return list;
        }
        // General properties at root level
        list.addAll(new ConfigElement(cfg.getCategory(FirstAidConfig.CATEGORY_GENERAL)).getChildElements());
        // Sub-categories
        String[] categories = new String[] { FirstAidConfig.CATEGORY_DAMAGE_SYSTEM,
            FirstAidConfig.CATEGORY_INTERNAL_HEALING, FirstAidConfig.CATEGORY_EXTERNAL_HEALING,
            FirstAidConfig.CATEGORY_LOCATIONAL_ARMOR, FirstAidConfig.CATEGORY_ENCHANTMENT_HANDLING,
            FirstAidConfig.CATEGORY_DEBUFFS, FirstAidConfig.CATEGORY_OVERLAY };
        for (String cat : categories) {
            list.add(new ConfigElement(cfg.getCategory(cat)));
        }
        return list;
    }

    @Override
    public void initGui() {
        if (this.entryList != null) {
            this.entryList.listEntries.addAll(removedEntries);
        }
        super.initGui();
        if (this.entryList != null) {
            this.entryList.listEntries.removeAll(removedEntries);
        }
        setupButton();
    }

    @SuppressWarnings("unchecked")
    private void setupButton() {
        if (this.toggleButton != null) {
            this.buttonList.remove(this.toggleButton);
        }
        this.toggleButton = new GuiButton(1999, 0, 0, 80, 20, "Show " + (isAdvanced ? "less" : "more"));
        this.buttonList.add(this.toggleButton);
        if (this.entryList == null) {
            return;
        }
        if (isAdvanced) {
            this.entryList.listEntries.addAll(removedEntries);
            removedEntries.clear();
        } else {
            ListIterator<GuiConfigEntries.IConfigEntry> iterator = this.entryList.listEntries.listIterator();
            while (iterator.hasNext()) {
                GuiConfigEntries.IConfigEntry next = iterator.next();
                String elemName = next.getConfigElement() != null ? next.getConfigElement()
                    .getName() : null;
                if (elemName != null && ADVANCED_OPTIONS.contains(elemName.toLowerCase(Locale.ENGLISH))) {
                    removedEntries.add(next);
                    iterator.remove();
                }
            }
        }
        for (int i = 0; i < this.entryList.listEntries.size(); i++) {
            GuiConfigEntries.IConfigEntry guiEntry = this.entryList.listEntries.get(i);
            if (guiEntry instanceof GuiConfigEntries.CategoryEntry && !(guiEntry instanceof CustomCategoryEntry)) {
                GuiConfigEntries.CategoryEntry entry = (GuiConfigEntries.CategoryEntry) guiEntry;
                this.entryList.listEntries
                    .set(i, new CustomCategoryEntry(this, this.entryList, entry.getConfigElement()));
            }
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 1999) {
            isAdvanced = !isAdvanced;
            setupButton();
        } else if (button.id == 2000 && this.parentScreen instanceof GuiModList) {
            isAdvanced = false;
            super.actionPerformed(button);
        } else {
            super.actionPerformed(button);
        }
    }
}
