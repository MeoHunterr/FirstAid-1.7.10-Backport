package ichttt.mods.firstaid.common.apiimpl;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

import org.apache.commons.lang3.tuple.Pair;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;

import ichttt.mods.firstaid.FirstAid;
import ichttt.mods.firstaid.api.FirstAidRegistry;
import ichttt.mods.firstaid.api.IDamageDistribution;
import ichttt.mods.firstaid.api.damagesystem.AbstractPartHealer;
import ichttt.mods.firstaid.api.debuff.IDebuff;
import ichttt.mods.firstaid.api.debuff.builder.IDebuffBuilder;
import ichttt.mods.firstaid.api.enums.EnumDebuffSlot;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import ichttt.mods.firstaid.common.FirstAidConfig;
import ichttt.mods.firstaid.common.damagesystem.debuff.ConstantDebuff;
import ichttt.mods.firstaid.common.damagesystem.debuff.OnHitDebuff;
import ichttt.mods.firstaid.common.damagesystem.debuff.SharedDebuff;
import ichttt.mods.firstaid.common.damagesystem.distribution.RandomDamageDistribution;
import ichttt.mods.firstaid.common.damagesystem.distribution.StandardDamageDistribution;
import ichttt.mods.firstaid.common.util.CommonUtils;

public class FirstAidRegistryImpl extends FirstAidRegistry {

    public static final FirstAidRegistryImpl INSTANCE = new FirstAidRegistryImpl();
    private static final IDebuff[] EMPTY_DEBUFFS = new IDebuff[0];

    private final Map<String, IDamageDistribution> distributionMap = new HashMap<String, IDamageDistribution>();
    private final List<Pair<Predicate<DamageSource>, IDamageDistribution>> dynamicDistributions = new ArrayList<Pair<Predicate<DamageSource>, IDamageDistribution>>();
    private final Map<Item, Pair<Function<ItemStack, AbstractPartHealer>, Function<ItemStack, Integer>>> healerMap = new HashMap<Item, Pair<Function<ItemStack, AbstractPartHealer>, Function<ItemStack, Integer>>>();
    private final Multimap<EnumDebuffSlot, Supplier<IDebuff>> rawDebuffMap = ArrayListMultimap.create();
    private Map<EnumDebuffSlot, List<Supplier<IDebuff>>> bakedDebuffMap;
    private boolean registrationAllowed = true;

    public static void finish() {
        INSTANCE.finalizeRegistry();
    }

    private void finalizeRegistry() {
        if (!registrationAllowed) {
            return;
        }
        if (FirstAidRegistry.getImpl() != INSTANCE) {
            FirstAid.LOG.warn(
                "FirstAidRegistry implementation was replaced with {}; skipping internal finalization checks.",
                FirstAidRegistry.getImpl());
        }
        registrationAllowed = false;
        Map<EnumDebuffSlot, List<Supplier<IDebuff>>> baked = new EnumMap<EnumDebuffSlot, List<Supplier<IDebuff>>>(
            EnumDebuffSlot.class);
        for (EnumDebuffSlot slot : EnumDebuffSlot.values()) {
            Collection<Supplier<IDebuff>> suppliers = rawDebuffMap.get(slot);
            if (suppliers == null || suppliers.isEmpty()) {
                baked.put(slot, Collections.<Supplier<IDebuff>>emptyList());
            } else {
                baked.put(slot, new ArrayList<Supplier<IDebuff>>(suppliers));
            }
        }
        bakedDebuffMap = baked;
        if (FirstAidConfig.debug) {
            FirstAid.LOG.info(
                "Finalized FirstAidRegistry: {} static distributions, {} dynamic distributions, {} healing items.",
                distributionMap.size(),
                dynamicDistributions.size(),
                healerMap.size());
        }
    }

    private void verifyRegistrationAllowed() {
        if (!registrationAllowed) {
            throw new IllegalStateException("FirstAidRegistry is already finalized; registration is closed.");
        }
    }

    public void registerDistributionStatic(@Nonnull String damageType, @Nonnull IDamageDistribution distribution) {
        verifyRegistrationAllowed();
        Objects.requireNonNull(damageType, "damageType cannot be null");
        Objects.requireNonNull(distribution, "distribution cannot be null");
        if (distributionMap.containsKey(damageType)) {
            FirstAid.LOG.info(
                "Damage distribution for {} is being overridden by mod {}",
                damageType,
                CommonUtils.getActiveModidSafe());
        }
        distributionMap.put(damageType, distribution);
    }

    public void registerDistributionDynamic(@Nonnull Predicate<DamageSource> matcher,
        @Nonnull IDamageDistribution distribution) {
        verifyRegistrationAllowed();
        Objects.requireNonNull(matcher, "matcher cannot be null");
        Objects.requireNonNull(distribution, "distribution cannot be null");
        dynamicDistributions.add(Pair.of(matcher, distribution));
    }

    @Override
    @Deprecated
    public void bindDamageSourceStandard(@Nonnull String damageType,
        @Nonnull List<Pair<Integer, EnumPlayerPart[]>> priorityTable) {
        registerDistributionStatic(damageType, new StandardDamageDistribution(priorityTable, false, true));
    }

    @Override
    @Deprecated
    public void bindDamageSourceRandom(@Nonnull String damageType, boolean nearestFirst, boolean tryNoKill) {
        IDamageDistribution distribution;
        if (nearestFirst) {
            distribution = tryNoKill ? RandomDamageDistribution.NEAREST_NOKILL : RandomDamageDistribution.NEAREST_KILL;
        } else {
            distribution = tryNoKill ? RandomDamageDistribution.ANY_NOKILL : RandomDamageDistribution.ANY_KILL;
        }
        registerDistributionStatic(damageType, distribution);
    }

    @Override
    @Deprecated
    public void bindDamageSourceCustom(@Nonnull String damageType, @Nonnull IDamageDistribution distributionTable) {
        registerDistributionStatic(damageType, distributionTable);
    }

    @Override
    public void registerDebuff(@Nonnull EnumDebuffSlot slot, @Nonnull IDebuffBuilder builder) {
        verifyRegistrationAllowed();
        Objects.requireNonNull(slot, "slot cannot be null");
        Objects.requireNonNull(builder, "builder cannot be null");
        if (!(builder instanceof DebuffBuilder)) {
            throw new IllegalArgumentException(
                "Unsupported IDebuffBuilder implementation: " + builder.getClass()
                    .getName());
        }
        final DebuffBuilder impl = (DebuffBuilder) builder;
        if (impl.map.isEmpty()) {
            throw new IllegalArgumentException("Debuff map cannot be empty for potion " + impl.potionName);
        }
        final BooleanSupplier condition = impl.isEnabledSupplier != null ? impl.isEnabledSupplier : () -> true;
        Supplier<IDebuff> supplier;
        if (impl.isOnHit) {
            supplier = () -> new OnHitDebuff(impl.potionName, impl.map, condition, impl.soundName);
        } else {
            if (impl.soundName != null) {
                throw new IllegalArgumentException(
                    "Tried to register sound effect " + impl.soundName
                        + " on constant debuff for potion "
                        + impl.potionName);
            }
            supplier = () -> new ConstantDebuff(impl.potionName, impl.map, condition);
        }
        registerDebuff(slot, supplier);
    }

    @Override
    public void registerDebuff(@Nonnull EnumDebuffSlot slot, @Nonnull final Supplier<IDebuff> debuffSupplier) {
        verifyRegistrationAllowed();
        Objects.requireNonNull(slot, "slot cannot be null");
        Objects.requireNonNull(debuffSupplier, "debuffSupplier cannot be null");
        if (slot.playerParts.length > 1) {
            rawDebuffMap.put(slot, () -> {
                IDebuff created = debuffSupplier.get();
                return created instanceof SharedDebuff ? created : new SharedDebuff(created, slot);
            });
        } else {
            rawDebuffMap.put(slot, debuffSupplier);
        }
    }

    @Override
    @Deprecated
    public void registerDebuff(@Nonnull EnumDebuffSlot slot, @Nonnull final IDebuff debuff) {
        Objects.requireNonNull(debuff, "debuff cannot be null");
        registerDebuff(slot, (Supplier<IDebuff>) () -> debuff.copy());
    }

    @Override
    public void registerHealingType(@Nonnull Item item, @Nonnull Function<ItemStack, AbstractPartHealer> factory,
        @Nonnull Function<ItemStack, Integer> applyTime) {
        Objects.requireNonNull(item, "item cannot be null");
        Objects.requireNonNull(factory, "factory cannot be null");
        Objects.requireNonNull(applyTime, "applyTime cannot be null");
        if (healerMap.containsKey(item)) {
            FirstAid.LOG.info(
                "Healing type override detected for item {} by mod {}",
                item.getUnlocalizedName(),
                CommonUtils.getActiveModidSafe());
        }
        healerMap.put(item, Pair.of(factory, applyTime));
    }

    @Override
    @Deprecated
    public void registerHealingType(@Nonnull Item item, @Nonnull Function<ItemStack, AbstractPartHealer> factory,
        final int applyTime) {
        registerHealingType(item, factory, (Function<ItemStack, Integer>) stack -> Integer.valueOf(applyTime));
    }

    @Override
    @Nullable
    public AbstractPartHealer getPartHealer(@Nullable ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        Pair<Function<ItemStack, AbstractPartHealer>, Function<ItemStack, Integer>> pair = healerMap
            .get(stack.getItem());
        return pair == null ? null
            : pair.getLeft()
                .apply(stack);
    }

    @Override
    @Nullable
    public Integer getPartHealingTime(@Nullable ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        Pair<Function<ItemStack, AbstractPartHealer>, Function<ItemStack, Integer>> pair = healerMap
            .get(stack.getItem());
        return pair == null ? null
            : pair.getRight()
                .apply(stack);
    }

    @Override
    @Nullable
    @Deprecated
    public Integer getPartHealingTime(@Nullable Item item) {
        if (item == null) {
            return null;
        }
        return getPartHealingTime(new ItemStack(item, 1));
    }

    @Override
    @Nullable
    public IDamageDistribution getDamageDistributionForSource(@Nullable DamageSource source) {
        if (source == null) {
            return null;
        }
        if (source.damageType != null) {
            IDamageDistribution staticDist = distributionMap.get(source.damageType);
            if (staticDist != null) {
                return staticDist;
            }
        }
        for (Pair<Predicate<DamageSource>, IDamageDistribution> pair : dynamicDistributions) {
            try {
                if (pair.getLeft()
                    .test(source)) {
                    return pair.getRight();
                }
            } catch (Exception e) {
                FirstAid.LOG.warn("Dynamic damage distribution matcher threw exception for {}", source.damageType, e);
            }
        }
        return null;
    }

    @Override
    @Nonnull
    @Deprecated
    public IDamageDistribution getDamageDistribution(@Nullable DamageSource source) {
        IDamageDistribution dist = getDamageDistributionForSource(source);
        return dist != null ? dist : RandomDamageDistribution.getDefault();
    }

    public boolean hasExplicitDamageDistribution(@Nullable DamageSource source) {
        return getDamageDistributionForSource(source) != null;
    }

    @Override
    @Nonnull
    public IDebuff[] getDebuffs(@Nonnull EnumDebuffSlot slot) {
        Collection<Supplier<IDebuff>> suppliers = bakedDebuffMap != null ? bakedDebuffMap.get(slot)
            : rawDebuffMap.get(slot);
        if (suppliers == null || suppliers.isEmpty()) {
            return EMPTY_DEBUFFS;
        }
        IDebuff[] result = new IDebuff[suppliers.size()];
        int i = 0;
        for (Supplier<IDebuff> supplier : suppliers) {
            result[i++] = supplier.get();
        }
        return result;
    }
}
