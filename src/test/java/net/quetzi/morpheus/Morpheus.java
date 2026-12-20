package net.quetzi.morpheus;

import java.util.HashMap;
import java.util.Map;

import net.quetzi.morpheus.api.INewDayHandler;

public class Morpheus {

    public static final Map<Integer, Object> playerSleepStatus = new HashMap<Integer, Object>();
    public static int perc = 50;
    public static Register register = new Register();

    public static class Register {

        public void registerHandler(INewDayHandler handler, int id) {
            MorpheusRegistry.registry.put(Integer.valueOf(id), handler);
        }
    }
}
