package ichttt.mods.firstaid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Hashtable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.quetzi.morpheus.Morpheus;
import net.quetzi.morpheus.MorpheusRegistry;
import net.quetzi.morpheus.api.INewDayHandler;

import org.junit.Before;
import org.junit.Test;

import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.util.MorpheusHelper;

public class MorpheusHelperTest {

    private static class RecordingHandler implements INewDayHandler {

        int startNewDayCalls = 0;

        @Override
        public void startNewDay() {
            startNewDayCalls++;
        }

        @Override
        public String getName() {
            return "old-handler";
        }

        @Override
        public boolean isEnabled() {
            return true;
        }

        @Override
        public byte getByteValue() {
            return (byte) 1;
        }

        @Override
        public short getShortValue() {
            return (short) 2;
        }

        @Override
        public int getIntValue() {
            return 3;
        }

        @Override
        public long getLongValue() {
            return 4L;
        }

        @Override
        public float getFloatValue() {
            return 5F;
        }

        @Override
        public double getDoubleValue() {
            return 6D;
        }

        @Override
        public char getCharValue() {
            return 'A';
        }
    }

    private static class ThrowingHandler extends RecordingHandler {

        @Override
        public void startNewDay() {
            throw new IllegalStateException("startNewDay-failure");
        }

        @Override
        public String getName() {
            throw new IllegalArgumentException("getName-failure");
        }
    }

    public static class SleepStateStub {

        private final int sleeping;
        private final int percent;

        public SleepStateStub(int sleeping, int percent) {
            this.sleeping = sleeping;
            this.percent = percent;
        }

        public int getSleepingPlayers() {
            return sleeping;
        }

        public int getPercentSleeping() {
            return percent;
        }
    }

    @Before
    public void setUp() {
        TestHarness.resetState();
        FirstAidConfig.externalHealing.sleepHealPercentage = 0D;
        FirstAid.initServerConfig();
        TestHarness.setField(MorpheusHelper.class, null, "initialized", Boolean.FALSE);
        MorpheusRegistry.registry.clear();
        Morpheus.playerSleepStatus.clear();
        Morpheus.perc = 50;
        Morpheus.register = new Morpheus.Register();
    }

    @Test
    public void testReflectiveProxyForwardsStartNewDayAndOtherMethodsToParentHandler() {
        RecordingHandler oldHandler = new RecordingHandler();
        MorpheusRegistry.registry.put(Integer.valueOf(0), oldHandler);

        MorpheusHelper.register();

        Object registered = MorpheusRegistry.registry.get(Integer.valueOf(0));
        assertNotNull(registered);
        assertNotSame(
            "MorpheusHelper must register its proxy instead of keeping the old handler",
            oldHandler,
            registered);
        assertTrue(registered instanceof INewDayHandler);
        INewDayHandler proxy = (INewDayHandler) registered;

        assertEquals("old-handler", proxy.getName());
        assertTrue(proxy.isEnabled());
        assertEquals(3, proxy.getIntValue());
        assertEquals("FirstAidMorpheusHandlerProxy", proxy.toString());
        assertEquals(System.identityHashCode(proxy), proxy.hashCode());
        assertTrue(proxy.equals(proxy));
        assertFalse(proxy.equals(new Object()));

        proxy.startNewDay();
        assertEquals(1, oldHandler.startNewDayCalls);
    }

    @Test
    public void testNullParentHandlerHandlesStartNewDayAndPrimitiveDefaults() {
        MorpheusHelper.register();

        Object registered = MorpheusRegistry.registry.get(Integer.valueOf(0));
        assertNotNull(registered);
        assertTrue(registered instanceof INewDayHandler);
        INewDayHandler proxy = (INewDayHandler) registered;

        proxy.startNewDay();
        assertNull(proxy.getName());
        assertFalse(proxy.isEnabled());
        assertEquals((byte) 0, proxy.getByteValue());
        assertEquals((short) 0, proxy.getShortValue());
        assertEquals(0, proxy.getIntValue());
        assertEquals(0L, proxy.getLongValue());
        assertEquals(0F, proxy.getFloatValue(), 0F);
        assertEquals(0D, proxy.getDoubleValue(), 0D);
        assertEquals('\0', proxy.getCharValue());
    }

    @Test
    public void testParentExceptionIsUnwrappedFromInvocationTargetException() {
        MorpheusRegistry.registry.put(Integer.valueOf(0), new ThrowingHandler());
        MorpheusHelper.register();

        INewDayHandler proxy = (INewDayHandler) MorpheusRegistry.registry.get(Integer.valueOf(0));
        assertNotNull(proxy);

        try {
            proxy.startNewDay();
            fail("Expected IllegalStateException from parent startNewDay");
        } catch (IllegalStateException expected) {
            assertEquals("startNewDay-failure", expected.getMessage());
        }

        try {
            proxy.getName();
            fail("Expected IllegalArgumentException from parent getName");
        } catch (IllegalArgumentException expected) {
            assertEquals("getName-failure", expected.getMessage());
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testSleepHealRunsWhenSleepHealPercentageIsPositive() {
        FirstAidConfig.externalHealing.sleepHealPercentage = 0.5D;
        FirstAid.initServerConfig();

        WorldServer worldServer = TestHarness.allocate(WorldServer.class);
        worldServer.isRemote = false;
        worldServer.playerEntities = new ArrayList<EntityPlayer>();
        TestHarness.TestPlayerMP player = TestHarness.createServerPlayer(worldServer, "MorpheusSleeper");
        TestHarness.setField(EntityPlayer.class, player, "sleeping", Boolean.TRUE);
        TestHarness.setField(EntityPlayer.class, player, "sleepTimer", Integer.valueOf(100));
        worldServer.playerEntities.add(player);

        AbstractPlayerDamageModel model = PlayerDataManager.getDamageModel(player);
        assertNotNull(model);
        model.getFromEnum(EnumPlayerPart.HEAD).currentHealth = 1.0F;
        float beforeHealth = model.getFromEnum(EnumPlayerPart.HEAD).currentHealth;

        Morpheus.playerSleepStatus.put(Integer.valueOf(0), new SleepStateStub(1, 100));
        Morpheus.perc = 50;

        Hashtable<Integer, WorldServer> worlds = (Hashtable<Integer, WorldServer>) TestHarness
            .getField(DimensionManager.class, null, "worlds");
        WorldServer previousWorld = worlds.put(Integer.valueOf(0), worldServer);
        try {
            MorpheusHelper.register();
            INewDayHandler proxy = (INewDayHandler) MorpheusRegistry.registry.get(Integer.valueOf(0));
            assertNotNull(proxy);

            proxy.startNewDay();

            float afterHealth = model.getFromEnum(EnumPlayerPart.HEAD).currentHealth;
            assertTrue(
                "Expected Morpheus new day hook to heal sleeping player (before=" + beforeHealth
                    + ", after="
                    + afterHealth
                    + ")",
                afterHealth > beforeHealth);
        } finally {
            if (previousWorld != null) {
                worlds.put(Integer.valueOf(0), previousWorld);
            } else {
                worlds.remove(Integer.valueOf(0));
            }
        }
    }
}
