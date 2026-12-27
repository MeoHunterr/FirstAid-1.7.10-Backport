package ichttt.mods.firstaid.common;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.DamageSource;

import cpw.mods.fml.relauncher.ReflectionHelper;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.damagesystem.AbstractDamageablePart;
import ichttt.mods.firstaid.api.damagesystem.AbstractPlayerDamageModel;
import ichttt.mods.firstaid.common.damagesystem.distribution.DamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.HealthDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.eep.PlayerDataManager;
import ichttt.mods.firstaid.common.util.CommonUtils;

/**
 * Wraps Entity.dataWatcher on 1.7.10 servers to capture third-party setHealth calls (DataWatcher ID 6)
 * without requiring a coremod or Access Transformer.
 */
public class DataWatcherWrapper extends DataWatcher {

    public static final int HEALTH_WATCHER_ID = 6;

    private static final Field DATA_WATCHER_FIELD = findDataWatcherField();

    private final EntityPlayer player;
    private final DataWatcher parent;
    private boolean track = true;

    public DataWatcherWrapper(EntityPlayer player, DataWatcher parent) {
        super(player);
        this.player = player;
        this.parent = parent;
    }

    public static void attachIfEnabled(EntityPlayer player) {
        if (!FirstAidConfig.watchSetHealth || DATA_WATCHER_FIELD == null || player == null) {
            return;
        }
        try {
            DataWatcher current = player.getDataWatcher();
            if (current == null || current instanceof DataWatcherWrapper) {
                return;
            }
            DATA_WATCHER_FIELD.set(player, new DataWatcherWrapper(player, current));
        } catch (Exception e) {
            FirstAid.LOG.warn("Failed to attach DataWatcherWrapper to player", e);
        }
    }

    @Nullable
    public static DataWatcherWrapper getWrapper(EntityPlayer player) {
        if (player == null) {
            return null;
        }
        DataWatcher dw = player.getDataWatcher();
        return dw instanceof DataWatcherWrapper ? (DataWatcherWrapper) dw : null;
    }

    public void setHealthDirect(float value) {
        parent.updateObject(HEALTH_WATCHER_ID, Float.valueOf(value));
    }

    public void toggleTracking(boolean status) {
        if (FirstAidConfig.debug) {
            CommonUtils.debugLogStacktrace("Tracking status change from " + track + " to " + status);
        }
        this.track = status;
    }

    @Override
    public void updateObject(int id, Object value) {
        if (!track) {
            if (id != HEALTH_WATCHER_ID) {
                parent.updateObject(id, value);
            }
            return;
        }

        if (id == HEALTH_WATCHER_ID && value instanceof Float && player.worldObj != null && !player.worldObj.isRemote) {
            float aFloat = ((Float) value).floatValue();
            AbstractPlayerDamageModel damageModel = PlayerDataManager.getDamageModel(player);
            if (damageModel != null) {
                if (aFloat > player.getMaxHealth()) {
                    for (AbstractDamageablePart part : damageModel) {
                        part.currentHealth = part.getMaxHealth();
                    }
                    damageModel.scheduleResync();
                } else if (FirstAidConfig.watchSetHealth && !Float.isInfinite(aFloat)
                    && !Float.isNaN(aFloat)
                    && aFloat > 0F
                    && player instanceof EntityPlayerMP
                    && ((EntityPlayerMP) player).playerNetServerHandler != null) {
                        float orig = parent.getWatchableObjectFloat(HEALTH_WATCHER_ID);
                        if (orig > 0F && !Float.isNaN(orig) && !Float.isInfinite(orig)) {
                            if (FirstAid.scaleMaxHealth) {
                                double attrMax = player.getEntityAttribute(SharedMonsterAttributes.maxHealth)
                                    .getAttributeValue();
                                orig = Math.min(orig, (float) attrMax);
                            }
                            float healed = aFloat - orig;
                            if (Math.abs(healed) > 0.001F) {
                                if (healed < 0F) {
                                    if (FirstAidConfig.debug) {
                                        CommonUtils.debugLogStacktrace("DAMAGING via setHealth: " + (-healed));
                                    }
                                    DamageDistribution.handleDamageTaken(
                                        RandomDamageDistribution.getDefault(),
                                        damageModel,
                                        -healed,
                                        player,
                                        DamageSource.magic,
                                        true,
                                        true,
                                        true);
                                } else {
                                    if (FirstAidConfig.debug) {
                                        CommonUtils.debugLogStacktrace("HEALING via setHealth: " + healed);
                                    }
                                    HealthDistribution.addRandomHealth(healed, player, true);
                                }
                            }
                            return;
                        }
                    }
            }
        }
        parent.updateObject(id, value);
    }

    // ---------- Delegate remaining DataWatcher methods ----------

    @Override
    public void addObject(int id, Object object) {
        parent.addObject(id, object);
    }

    @Override
    public void addObjectByDataType(int id, int type) {
        parent.addObjectByDataType(id, type);
    }

    @Override
    public byte getWatchableObjectByte(int id) {
        return parent.getWatchableObjectByte(id);
    }

    @Override
    public short getWatchableObjectShort(int id) {
        return parent.getWatchableObjectShort(id);
    }

    @Override
    public int getWatchableObjectInt(int id) {
        return parent.getWatchableObjectInt(id);
    }

    @Override
    public float getWatchableObjectFloat(int id) {
        return parent.getWatchableObjectFloat(id);
    }

    @Override
    public String getWatchableObjectString(int id) {
        return parent.getWatchableObjectString(id);
    }

    @Override
    public ItemStack getWatchableObjectItemStack(int id) {
        return parent.getWatchableObjectItemStack(id);
    }

    @Override
    public void setObjectWatched(int id) {
        parent.setObjectWatched(id);
    }

    @Override
    public boolean hasChanges() {
        return parent.hasChanges();
    }

    @Override
    public List<DataWatcher.WatchableObject> getChanged() {
        return parent.getChanged();
    }

    @Override
    public void func_151509_a(PacketBuffer buffer) throws IOException {
        parent.func_151509_a(buffer);
    }

    @Override
    public List<DataWatcher.WatchableObject> getAllWatched() {
        return parent.getAllWatched();
    }

    @Override
    public void updateWatchedObjectsFromList(List<DataWatcher.WatchableObject> list) {
        parent.updateWatchedObjectsFromList(list);
    }

    @Override
    public boolean getIsBlank() {
        return parent.getIsBlank();
    }

    @Override
    public void func_111144_e() {
        parent.func_111144_e();
    }

    private static Field findDataWatcherField() {
        try {
            return ReflectionHelper.findField(Entity.class, "dataWatcher", "field_70180_af");
        } catch (Exception e) {
            FirstAid.LOG.warn("Unable to locate Entity.dataWatcher field; watchSetHealth will be inactive.", e);
            return null;
        }
    }
}
