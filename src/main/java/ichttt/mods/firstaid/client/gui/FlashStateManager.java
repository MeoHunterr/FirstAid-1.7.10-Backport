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
        if (isPaused()) {
            return false;
        }
        currentState = (int) ((worldTime - startTime) / 150L) + 1;
        if (currentState >= 8) {
            currentState = 0;
        }
        if (isPaused()) {
            return false;
        }
        return currentState % 2 == 0;
    }

    public boolean isPaused() {
        return currentState == 0;
    }
}
