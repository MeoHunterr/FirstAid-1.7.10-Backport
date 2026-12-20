package ichttt.mods.firstaid.common.util;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;

/**
 * Reflection-based optional compatibility module for Morpheus on Minecraft 1.7.10.
 * Avoids any compile-time dependency on Morpheus.
 */
public class MorpheusHelper {

    private static boolean initialized = false;

    @SuppressWarnings("unchecked")
    public static void register() {
        if (initialized) {
            return;
        }
        try {
            Class<?> handlerInterface = Class.forName("net.quetzi.morpheus.api.INewDayHandler");
            Class<?> registryClass = Class.forName("net.quetzi.morpheus.MorpheusRegistry");
            Class<?> morpheusClass = Class.forName("net.quetzi.morpheus.Morpheus");

            Field registryMapField = registryClass.getField("registry");
            Map<Integer, Object> registryMap = (Map<Integer, Object>) registryMapField.get(null);
            final Object oldHandler = registryMap != null ? registryMap.get(Integer.valueOf(0)) : null;

            final Field sleepStatusField = morpheusClass.getField("playerSleepStatus");
            final Field percField = morpheusClass.getField("perc");
            Field registerField = morpheusClass.getField("register");
            Object morpheusRegister = registerField.get(null);

            Object proxy = Proxy.newProxyInstance(
                handlerInterface.getClassLoader(),
                new Class<?>[] { handlerInterface },
                new InvocationHandler() {

                    @Override
                    public Object invoke(Object proxyObj, Method method, Object[] args) throws Throwable {
                        if ("startNewDay".equals(method.getName())) {
                            if (oldHandler != null) {
                                try {
                                    method.invoke(oldHandler, args);
                                } catch (InvocationTargetException e) {
                                    throw e.getTargetException() != null ? e.getTargetException() : e;
                                }
                            }
                            handleMorpheusNewDay(sleepStatusField, percField);
                            return null;
                        }
                        if (method.getDeclaringClass() == Object.class) {
                            if ("equals".equals(method.getName())) {
                                return Boolean.valueOf(proxyObj == (args != null && args.length > 0 ? args[0] : null));
                            }
                            if ("hashCode".equals(method.getName())) {
                                return Integer.valueOf(System.identityHashCode(proxyObj));
                            }
                            if ("toString".equals(method.getName())) {
                                return "FirstAidMorpheusHandlerProxy";
                            }
                        }
                        if (oldHandler != null) {
                            try {
                                return method.invoke(oldHandler, args);
                            } catch (InvocationTargetException e) {
                                throw e.getTargetException() != null ? e.getTargetException() : e;
                            }
                        }
                        return defaultValueFor(method.getReturnType());
                    }
                });

            Method registerHandler = morpheusRegister.getClass()
                .getMethod("registerHandler", handlerInterface, int.class);
            registerHandler.invoke(morpheusRegister, proxy, Integer.valueOf(0));
            initialized = true;
            FirstAid.LOG.info(
                "Morpheus present - enabled reflection compatibility module. Parent: {}",
                oldHandler != null ? oldHandler.getClass()
                    .getName() : "null");
        } catch (Throwable t) {
            FirstAid.LOG.warn("Could not initialize optional Morpheus compatibility module: {}", t.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private static void handleMorpheusNewDay(Field sleepStatusField, Field percField) {
        FirstAidConfig.ExternalHealing healCfg = FirstAid.activeHealingConfig != null ? FirstAid.activeHealingConfig
            : FirstAidConfig.externalHealing;
        if (healCfg.sleepHealPercentage <= 0.0D) {
            return;
        }
        try {
            Map<Integer, Object> statusMap = (Map<Integer, Object>) sleepStatusField.get(null);
            Object sleepState = statusMap != null ? statusMap.get(Integer.valueOf(0)) : null;
            if (sleepState == null) {
                return;
            }
            int sleeping = ((Integer) sleepState.getClass()
                .getMethod("getSleepingPlayers")
                .invoke(sleepState)).intValue();
            int percent = ((Integer) sleepState.getClass()
                .getMethod("getPercentSleeping")
                .invoke(sleepState)).intValue();
            int requiredPerc = percField.getInt(null);
            if (sleeping > 0 && percent >= requiredPerc) {
                World world = DimensionManager.getWorld(0);
                if (world == null) {
                    return;
                }
                for (Object obj : world.playerEntities) {
                    if (obj instanceof EntityPlayer) {
                        EntityPlayer player = (EntityPlayer) obj;
                        if (player.isPlayerFullyAsleep()) {
                            AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
                            if (model != null) {
                                model.sleepHeal(player);
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
            FirstAid.LOG.warn("Error running Morpheus sleepHeal hook: {}", t.getMessage());
        }
    }

    private static Object defaultValueFor(Class<?> returnType) {
        if (returnType == null || !returnType.isPrimitive() || returnType == void.class) {
            return null;
        }
        if (returnType == boolean.class) {
            return Boolean.FALSE;
        }
        if (returnType == byte.class) {
            return Byte.valueOf((byte) 0);
        }
        if (returnType == short.class) {
            return Short.valueOf((short) 0);
        }
        if (returnType == int.class) {
            return Integer.valueOf(0);
        }
        if (returnType == long.class) {
            return Long.valueOf(0L);
        }
        if (returnType == float.class) {
            return Float.valueOf(0F);
        }
        if (returnType == double.class) {
            return Double.valueOf(0D);
        }
        if (returnType == char.class) {
            return Character.valueOf('\0');
        }
        return null;
    }
}
