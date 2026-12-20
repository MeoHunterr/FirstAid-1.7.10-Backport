package ichttt.mods.firstaid.common.util;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIAttackOnCollide;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import org.apache.commons.lang3.tuple.Pair;

import cpw.mods.fml.relauncher.ReflectionHelper;
import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.AABBAlignedBoundingBox;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.distribution.StandardDamageDistribution;

public class PlayerSizeHelper {

    private static final Map<Integer, AABBAlignedBoundingBox> NORMAL_BOXES;
    private static final Map<Integer, AABBAlignedBoundingBox> SNEAKING_BOXES;

    static {
        Map<Integer, AABBAlignedBoundingBox> builder = new LinkedHashMap<Integer, AABBAlignedBoundingBox>();
        builder.put(EnumPlayerPart.ARMOR_SLOT_BOOTS, new AABBAlignedBoundingBox(0D, 0D, 0D, 1D, 0.15D, 1D));
        builder.put(EnumPlayerPart.ARMOR_SLOT_LEGGINGS, new AABBAlignedBoundingBox(0D, 0.15D, 0D, 1D, 0.45D, 1D));
        builder.put(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, new AABBAlignedBoundingBox(0D, 0.45D, 0D, 1D, 0.8D, 1D));
        builder.put(EnumPlayerPart.ARMOR_SLOT_HELMET, new AABBAlignedBoundingBox(0D, 0.8D, 0D, 1D, 1D, 1D));
        NORMAL_BOXES = Collections.unmodifiableMap(builder);

        builder = new LinkedHashMap<Integer, AABBAlignedBoundingBox>();
        builder.put(EnumPlayerPart.ARMOR_SLOT_BOOTS, new AABBAlignedBoundingBox(0D, 0D, 0D, 1D, 0.15D, 1D));
        builder.put(EnumPlayerPart.ARMOR_SLOT_LEGGINGS, new AABBAlignedBoundingBox(0D, 0.15D, 0D, 1D, 0.4D, 1D));
        builder.put(EnumPlayerPart.ARMOR_SLOT_CHESTPLATE, new AABBAlignedBoundingBox(0D, 0.4D, 0D, 1D, 0.75D, 1D));
        builder.put(EnumPlayerPart.ARMOR_SLOT_HELMET, new AABBAlignedBoundingBox(0D, 0.75D, 0D, 1D, 1D, 1D));
        SNEAKING_BOXES = Collections.unmodifiableMap(builder);
    }

    @Nonnull
    public static Map<Integer, AABBAlignedBoundingBox> getBoxes(Entity entity) {
        return entity != null && entity.isSneaking() ? SNEAKING_BOXES : NORMAL_BOXES;
    }

    @Nullable
    public static Integer getSlotTypeForProjectileHit(@Nullable Entity hittingObject, @Nullable EntityPlayer toTest) {
        if (hittingObject == null || toTest == null || toTest.boundingBox == null) {
            return null;
        }
        Map<Integer, AABBAlignedBoundingBox> toUse = getBoxes(toTest);
        Vec3 oldPosition = Vec3.createVectorHelper(hittingObject.posX, hittingObject.posY, hittingObject.posZ);
        Vec3 newPosition = Vec3.createVectorHelper(
            hittingObject.posX + hittingObject.motionX,
            hittingObject.posY + hittingObject.motionY,
            hittingObject.posZ + hittingObject.motionZ);

        float[] inflationSteps = new float[] { 0.01F, 0.1F, 0.2F, 0.3F };
        for (float inflation : inflationSteps) {
            Integer bestSlot = null;
            double bestValue = Double.MAX_VALUE;
            for (Map.Entry<Integer, AABBAlignedBoundingBox> entry : toUse.entrySet()) {
                AxisAlignedBB axisAlignedBB = entry.getValue()
                    .createAABB(toTest.boundingBox)
                    .expand(inflation, inflation, inflation);
                MovingObjectPosition mop = axisAlignedBB.calculateIntercept(oldPosition, newPosition);
                if (mop != null && mop.hitVec != null) {
                    double distSq = oldPosition.squareDistanceTo(mop.hitVec);
                    if (distSq < bestValue) {
                        bestSlot = entry.getKey();
                        bestValue = distSq;
                    }
                }
            }
            if (bestSlot != null) {
                if (FirstAidConfig.debug) {
                    FirstAid.LOG.info("getSlotTypeForProjectileHit: Inflation: {} best slot: {}", inflation, bestSlot);
                }
                return bestSlot;
            }
        }

        // Fallback to Y-band check when projectile motion is zeroed or already inside AABB
        if (hittingObject.boundingBox != null) {
            double hitMidY = (hittingObject.boundingBox.minY + hittingObject.boundingBox.maxY) * 0.5D;
            double playerHeight = toTest.boundingBox.maxY - toTest.boundingBox.minY;
            if (playerHeight > 0.0D) {
                double relY = (hitMidY - toTest.boundingBox.minY) / playerHeight;
                if (relY >= (toTest.isSneaking() ? 0.75D : 0.80D)) {
                    return EnumPlayerPart.ARMOR_SLOT_HELMET;
                } else if (relY >= (toTest.isSneaking() ? 0.40D : 0.45D)) {
                    return EnumPlayerPart.ARMOR_SLOT_CHESTPLATE;
                } else if (relY >= 0.15D) {
                    return EnumPlayerPart.ARMOR_SLOT_LEGGINGS;
                } else {
                    return EnumPlayerPart.ARMOR_SLOT_BOOTS;
                }
            }
        }

        if (FirstAidConfig.debug) {
            FirstAid.LOG.info("getSlotTypeForProjectileHit: Not found!");
        }
        return null;
    }

    @Nullable
    public static IDamageDistribution getMeleeDistribution(@Nonnull EntityPlayer player, @Nonnull DamageSource source) {
        if (player.boundingBox == null) {
            return null;
        }
        Entity causingEntity = source.getEntity();
        if (causingEntity != null && causingEntity == source.getSourceOfDamage()
            && causingEntity instanceof EntityMob) {
            EntityMob mobEntity = (EntityMob) causingEntity;
            if (mobEntity.boundingBox == null) {
                return null;
            }
            if (isMobTargetingPlayerWithMelee(mobEntity, player)) {
                Map<Integer, AABBAlignedBoundingBox> boxes = getBoxes(player);
                if (!boxes.isEmpty()) {
                    List<Integer> allowedParts = new ArrayList<Integer>();
                    double expandXZ = mobEntity.width * 2.0F + player.width;
                    AxisAlignedBB mobAABB = mobEntity.boundingBox.expand(expandXZ, 0.0D, expandXZ);
                    for (Map.Entry<Integer, AABBAlignedBoundingBox> entry : boxes.entrySet()) {
                        AxisAlignedBB partAABB = entry.getValue()
                            .createAABB(player.boundingBox);
                        if (mobAABB.intersectsWith(partAABB)) {
                            allowedParts.add(entry.getKey());
                        }
                    }
                    if (FirstAidConfig.debug) {
                        FirstAid.LOG.info("getMeleeDistribution: Has distribution with {}", allowedParts);
                    }
                    double playerFootY = player.boundingBox.minY;
                    double mobFootY = mobEntity.boundingBox.minY;
                    if (allowedParts.isEmpty() && playerFootY > mobFootY
                        && (playerFootY - mobFootY) < mobEntity.width * 2.0F) {
                        if (FirstAidConfig.debug) {
                            FirstAid.LOG.info("Hack adding feet for melee mob");
                        }
                        allowedParts.add(EnumPlayerPart.ARMOR_SLOT_BOOTS);
                    }
                    if (!allowedParts.isEmpty() && allowedParts.size() < CommonUtils.ARMOR_SLOTS.length) {
                        List<Pair<Integer, EnumPlayerPart[]>> list = new ArrayList<Pair<Integer, EnumPlayerPart[]>>();
                        for (Integer allowedSlot : allowedParts) {
                            list.add(Pair.of(allowedSlot, CommonUtils.getPartArrayForSlot(allowedSlot.intValue())));
                        }
                        return new StandardDamageDistribution(list, true, true);
                    }
                }
            }
        }
        return null;
    }

    private static final Field EXECUTING_TASKS_FIELD = findExecutingTasksField();

    private static Field findExecutingTasksField() {
        try {
            return ReflectionHelper.findField(EntityAITasks.class, "executingTaskEntries", "field_75780_b");
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isMobTargetingPlayerWithMelee(EntityMob mob, EntityPlayer player) {
        if (mob.getAttackTarget() != player && mob.getEntityToAttack() != player) {
            return false;
        }
        if (mob.tasks == null) {
            return true;
        }
        if (mob.tasks.taskEntries == null || mob.tasks.taskEntries.isEmpty()) {
            // Classic 1.7.10 non-new-AI mobs (e.g. spiders) do not use EntityAITasks
            return true;
        }
        List<?> entriesToScan = mob.tasks.taskEntries;
        if (EXECUTING_TASKS_FIELD != null) {
            try {
                Object exec = EXECUTING_TASKS_FIELD.get(mob.tasks);
                if (exec instanceof List<?>) {
                    entriesToScan = (List<?>) exec;
                }
            } catch (Exception ignored) {
                entriesToScan = mob.tasks.taskEntries;
            }
        }
        for (Object obj : entriesToScan) {
            if (obj instanceof EntityAITasks.EntityAITaskEntry) {
                EntityAITasks.EntityAITaskEntry entry = (EntityAITasks.EntityAITaskEntry) obj;
                if (entry.action instanceof EntityAIAttackOnCollide) {
                    return true;
                }
            }
        }
        return false;
    }
}
