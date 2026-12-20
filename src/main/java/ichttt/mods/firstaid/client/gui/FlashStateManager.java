package ichttt.mods.firstaid.client.gui;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class FlashStateManager {

    private long startTime;
    private int currentState = 0;

    public void setActive(long startTime) {
        this.startTime = startTime;
        this.currentState = 1;
    }

    public boolean update(long worldTime) {
        if (currentState == 0) {
            return false;
        }
        if (worldTime - startTime > 150L) {
            startTime = worldTime;
            currentState++;
            if (currentState >= 8) {
                currentState = 0;
            }
        }
        return currentState % 2 == 0;
    }
}
