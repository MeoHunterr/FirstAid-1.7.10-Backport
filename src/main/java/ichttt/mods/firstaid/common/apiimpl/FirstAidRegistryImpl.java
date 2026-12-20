package ichttt.mods.firstaid.common.apiimpl;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

import org.apache.commons.lang3.tuple.Pair;

import com.google.common.base.Preconditions;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Multimap;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.FirstAidRegistry;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.debuff.IDebuff;
import ichttt.mods.firstaid.api.debuff.builder.IDebuffBuilder;
import ichttt.mods.firstaid.api.enums.EnumDebuffSlot;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.damagesystem.debuff.ConstantDebuff;
import ichttt.mods.firstaid.common.damagesystem.debuff.OnHitDebuff;
import ichttt.mods.firstaid.common.damagesystem.debuff.SharedDebuff;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.StandardDamageDistribution;
import ichttt.mods.firstaid.common.util.CommonUtils;

public class FirstAidRegistryImpl extends FirstAidRegistry {

    public static final FirstAidRegistryImpl INSTANCE = new FirstAidRegistryImpl();

    private final Map<String, IDamageDistribution> distributionMap = new HashMap<>();
    private final Map<Item, Pair<Function<ItemStack, AbstractPartHealer>, Integer>> healerMap = new HashMap<>();
    private final Multimap<EnumDebuffSlot, IDebuff> rawDebuffMap = HashMultimap.create();
    private ImmutableMap<EnumDebuffSlot, IDebuff[]> bakedDebuffMap;
    private boolean registrationAllowed = true;

    public static void setup() {
        FirstAidRegistry.setImpl(INSTANCE);
    }

    public static void finish() {
        FirstAidRegistry registryImpl = FirstAidRegistry.getImpl();
        if (registryImpl == null) {
            throw new IllegalStateException("FirstAidRegistry implementation has not been set!");
        }
        if (registryImpl != INSTANCE) {
            throw new IllegalStateException(
                "Unexpected FirstAidRegistry implementation: " + registryImpl.getClass()
                    .getName());
        }
        INSTANCE.buildDebuffs(true);
    }

    private void buildDebuffs(boolean finalizeRegistry) {
        if (!registrationAllowed) {
            return;
        }
        if (finalizeRegistry) {
            FirstAid.LOG.info("Finalizing FirstAid registry");
            registrationAllowed = false;
        }
        this.bakedDebuffMap = ImmutableMap.<EnumDebuffSlot, IDebuff[]>builder()
            .put(
                EnumDebuffSlot.HEAD,
                rawDebuffMap.get(EnumDebuffSlot.HEAD)
                    .toArray(new IDebuff[0]))
            .put(
                EnumDebuffSlot.BODY,
                rawDebuffMap.get(EnumDebuffSlot.BODY)
                    .toArray(new IDebuff[0]))
            .put(
                EnumDebuffSlot.ARMS,
                rawDebuffMap.get(EnumDebuffSlot.ARMS)
                    .toArray(new IDebuff[0]))
            .put(
                EnumDebuffSlot.LEGS_AND_FEET,
                rawDebuffMap.get(EnumDebuffSlot.LEGS_AND_FEET)
                    .toArray(new IDebuff[0]))
            .build();

        if (finalizeRegistry) {
            rawDebuffMap.clear();
        }
    }

    @Override
    public void bindDamageSourceStandard(@Nonnull String damageType,
        @Nonnull List<Pair<Integer, EnumPlayerPart[]>> priorityTable) {
        if (distributionMap.containsKey(damageType)) {
            FirstAid.LOG.info("Damage distribution override detected for source {}", damageType);
        }
        distributionMap.put(damageType, new StandardDamageDistribution(priorityTable));
    }

    @Override
    public void bindDamageSourceRandom(@Nonnull String damageType, boolean nearestFirst, boolean tryNoKill) {
        if (nearestFirst) {
            if (!tryNoKill) {
                distributionMap.remove(damageType);
            } else {
                distributionMap.put(damageType, RandomDamageDistribution.NEAREST_NOKILL);
            }
        } else {
            distributionMap
                .put(damageType, tryNoKill ? RandomDamageDistribution.ANY_NOKILL : RandomDamageDistribution.ANY_KILL);
        }
    }

    @Override
    public void bindDamageSourceCustom(@Nonnull String damageType, @Nonnull IDamageDistribution distributionTable) {
        distributionMap.put(damageType, distributionTable);
    }

    @Override
    public void registerDebuff(@Nonnull EnumDebuffSlot slot, @Nonnull IDebuffBuilder abstractBuilder) {
        DebuffBuilder builder;
        try {
            builder = (DebuffBuilder) abstractBuilder;
        } catch (ClassCastException e) {
            throw new IllegalArgumentException(
                "Builder must be an instance of DebuffBuilder obtained via DebuffBuilderFactory!",
                e);
        }
        FirstAid.LOG.debug(
            "Building debuff from mod {} for slot {} with potion {}, type = {}",
            CommonUtils.getActiveModidSafe(),
            slot,
            builder.potionName,
            builder.isOnHit ? "OnHit" : "Constant");
        BooleanSupplier isEnabled = builder.isEnabledSupplier != null ? builder.isEnabledSupplier : () -> true;
        Preconditions.checkArgument(!builder.map.isEmpty(), "Cannot register debuff with empty condition map");

        IDebuff debuff;
        if (builder.isOnHit) {
            debuff = new OnHitDebuff(builder.potionName, builder.map, isEnabled, builder.soundName);
        } else {
            Preconditions.checkArgument(builder.soundName == null, "Constant debuff cannot have a sound effect");
            debuff = new ConstantDebuff(builder.potionName, builder.map, isEnabled);
        }
        registerDebuff(slot, debuff);
    }

    @Override
    public void registerDebuff(@Nonnull EnumDebuffSlot slot, @Nonnull IDebuff debuff) {
        if (!registrationAllowed) {
            throw new IllegalStateException("Debuff registration must take place before postInit finishes");
        }
        if (slot.playerParts.length > 1 && !(debuff instanceof SharedDebuff)) {
            debuff = new SharedDebuff(debuff, slot);
        }
        rawDebuffMap.put(slot, debuff);
    }

    @Override
    public void registerHealingType(@Nonnull Item item, @Nonnull Function<ItemStack, AbstractPartHealer> factory,
        int applyTime) {
        if (healerMap.containsKey(item)) {
            FirstAid.LOG.info("Healing type override detected for item {}", item.getUnlocalizedName());
        }
        healerMap.put(item, Pair.of(factory, applyTime));
    }

    @Nullable
    @Override
    public AbstractPartHealer getPartHealer(@Nullable ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        Pair<Function<ItemStack, AbstractPartHealer>, Integer> pair = healerMap.get(stack.getItem());
        if (pair != null) {
            return pair.getLeft()
                .apply(stack);
        }
        return null;
    }

    @Nullable
    @Override
    public Integer getPartHealingTime(@Nullable Item item) {
        if (item == null) {
            return null;
        }
        Pair<Function<ItemStack, AbstractPartHealer>, Integer> pair = healerMap.get(item);
        return pair != null ? pair.getRight() : null;
    }

    @Nullable
    public IDamageDistribution getExplicitDamageDistribution(@Nullable DamageSource source) {
        if (source == null || source.damageType == null) {
            return null;
        }
        return distributionMap.get(source.damageType);
    }

    @Nonnull
    @Override
    public IDamageDistribution getDamageDistribution(@Nullable DamageSource source) {
        IDamageDistribution distribution = getExplicitDamageDistribution(source);
        if (distribution == null) {
            return RandomDamageDistribution.NEAREST_KILL;
        }
        return distribution;
    }

    @Nonnull
    @Override
    public IDebuff[] getDebuffs(@Nonnull EnumDebuffSlot slot) {
        if (bakedDebuffMap == null || registrationAllowed) {
            buildDebuffs(false);
        }
        IDebuff[] debuffs = bakedDebuffMap.get(slot);
        if (debuffs == null || debuffs.length == 0) {
            return new IDebuff[0];
        }
        IDebuff[] copies = new IDebuff[debuffs.length];
        for (int i = 0; i < debuffs.length; i++) {
            copies[i] = debuffs[i].copy();
        }
        return copies;
    }
}
