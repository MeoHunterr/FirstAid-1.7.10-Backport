package ichttt.mods.firstaid.client.config;

import net.minecraft.client.gui.GuiScreen;

import cpw.mods.fml.client.config.GuiConfig;
import cpw.mods.fml.client.config.GuiConfigEntries;
import cpw.mods.fml.client.config.IConfigElement;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class CustomCategoryEntry extends GuiConfigEntries.CategoryEntry {

    @SuppressWarnings("rawtypes")
    public CustomCategoryEntry(GuiConfig owningScreen, GuiConfigEntries owningEntryList, IConfigElement configElement) {
        super(owningScreen, owningEntryList, configElement);
    }

    @Override
    protected GuiScreen buildChildScreen() {
        return new GuiConfigScreen(
            this.owningScreen,
            this.configElement.getChildElements(),
            this.owningScreen.modID,
            this.owningScreen.allRequireWorldRestart || this.configElement.requiresWorldRestart(),
            this.owningScreen.allRequireMcRestart || this.configElement.requiresMcRestart(),
            this.owningScreen.title,
            ((this.owningScreen.titleLine2 == null ? "" : this.owningScreen.titleLine2) + " > " + this.name));
    }
}
