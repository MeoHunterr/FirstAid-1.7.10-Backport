package ichttt.mods.firstaid.common.util;

import javax.annotation.Nullable;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;

public class ProjectileHelper {

    private static final AxisAlignedBB HEAD_AABB = AxisAlignedBB.getBoundingBox(0.0D, 1.5D, 0.0D, 1.0D, 2.0D, 1.0D);
    private static final AxisAlignedBB MAIN_AABB = AxisAlignedBB.getBoundingBox(0.0D, 0.8D, 0.0D, 1.0D, 1.5D, 1.0D);
    private static final AxisAlignedBB LEG_AABB = AxisAlignedBB.getBoundingBox(0.0D, 0.4D, 0.0D, 1.0D, 0.8D, 1.0D);
    private static final AxisAlignedBB FEET_AABB = AxisAlignedBB.getBoundingBox(0.0D, 0.0D, 0.0D, 1.0D, 0.4D, 1.0D);

    @Nullable
    public static Integer getPartByPosition(@Nullable Entity hittingObject, @Nullable EntityPlayer toTrack) {
        if (hittingObject == null || toTrack == null || hittingObject.boundingBox == null) {
            return null;
        }
        if (testAABB(hittingObject, toTrack, HEAD_AABB)) {
            return EnumPlayerPart.ARMOR_SLOT_HELMET;
        }
        if (testAABB(hittingObject, toTrack, MAIN_AABB)) {
            return EnumPlayerPart.ARMOR_SLOT_CHESTPLATE;
        }
        if (testAABB(hittingObject, toTrack, LEG_AABB)) {
            return EnumPlayerPart.ARMOR_SLOT_LEGGINGS;
        }
        if (testAABB(hittingObject, toTrack, FEET_AABB)) {
            return EnumPlayerPart.ARMOR_SLOT_BOOTS;
        }
        return null;
    }

    private static boolean testAABB(Entity hittingObject, EntityPlayer toTest, AxisAlignedBB aabb) {
        AxisAlignedBB hitBox = hittingObject.boundingBox;
        double playerFeetY = toTest.boundingBox != null ? toTest.boundingBox.minY : toTest.posY;
        return (hitBox.minY - playerFeetY) < aabb.maxY && (hitBox.maxY - playerFeetY) > aabb.minY;
    }
}
