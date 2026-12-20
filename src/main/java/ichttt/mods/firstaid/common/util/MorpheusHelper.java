package ichttt.mods.firstaid.common.util;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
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
                                method.invoke(oldHandler);
                            }
                            handleMorpheusNewDay(sleepStatusField, percField);
                            return null;
                        }
                        return method.invoke(this, args);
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
}
