package ichttt.mods.firstaid.client.util;

import java.util.Calendar;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import ichttt.mods.firstaid.common.FirstAidConfig;

@SideOnly(Side.CLIENT)
public class EventCalendar {

    public static final boolean disableEasterEggs = Boolean
        .parseBoolean(System.getProperty("firstaid.disableEasterEgg", "false"));

    private static boolean isNewYear;
    private static boolean isValentinesDay;
    private static boolean isAFDay;
    private static boolean isHalloween;
    private static boolean isChristmas;

    public static int day;

    public static void checkDate() {
        if (disableEasterEggs) {
            return;
        }
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(System.currentTimeMillis());

        day = calendar.get(Calendar.DAY_OF_MONTH);
        switch (calendar.get(Calendar.MONTH)) {
            case Calendar.JANUARY:
                if (day == 1) {
                    isNewYear = true;
                }
                break;
            case Calendar.FEBRUARY:
                if (day == 14) {
                    isValentinesDay = true;
                }
                break;
            case Calendar.APRIL:
                if (day == 1) {
                    isAFDay = true;
                }
                break;
            case Calendar.OCTOBER:
                if (day == 31) {
                    isHalloween = true;
                }
                break;
            case Calendar.DECEMBER:
                if (day == 25) {
                    isChristmas = true;
                }
                break;
            default:
                break;
        }
    }

    public static boolean isGuiFun() {
        return FirstAidConfig.overlay.enableEasterEggs && (isNewYear || isHalloween || isAFDay);
    }

    public static boolean isNewYear() {
        return isNewYear;
    }

    public static boolean isValentinesDay() {
        return isValentinesDay;
    }

    public static boolean isAFDay() {
        return isAFDay;
    }

    public static boolean isHalloween() {
        return isHalloween;
    }

    public static boolean isChristmas() {
        return isChristmas;
    }
}
