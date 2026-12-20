# PARITY_AUDIT.md — Strict Parity Audit (1.11.2 → 1.7.10)

**Scope:** Line-by-line audit comparing every class, formula, constant, branch, packet, and resource between `ref/FirstAid-1.11.2/src/main` (65 Java files, 14 resource files) and `src/main` (56 Java files, 10 resource files).

**Classification Legend:**
- `[MATCH]` — Logic, formulas, constants, and branches match 1.11.2.
- `[FIXED_6C]` — Previously `[BUG_OR_MISMATCH]` or `[MISSING]`, fixed/implemented in Phase 6C and locked by automated tests (`60/60 PASS`).
- `[EXPECTED_1710_DIFF]` — Intentional difference required by Minecraft/Forge 1.7.10 API limits or dedicated server / mod-compat standards in `RULES.md`.
- `[DEFERRED]` — Intentionally deferred (non-critical cosmetic/optional features not required for 1.7.10 server parity).

---

## Executive Summary

| Category | Pre-6C | Post-6C |
| --- | :---: | :---: |
| `[BUG_OR_MISMATCH]` | 14 (2 Critical, 4 High, 5 Medium, 3 Low) | **0** (14/14 `[FIXED_6C]`) |
| `[MISSING]` | 7 | **0** (4 `[FIXED_6C]`, 3 `[DEFERRED]`) |
| `[EXPECTED_1710_DIFF]` | 16 | 17 (incl. EnviroMine mappings kept) |
| `[MATCH]` | 36 | 54 (incl. 18 `[FIXED_6C]`) |

**Automated Test Verification (Phase 6B + 6C):** `VERSION=1.0.0 ./gradlew clean test build` — **60/60 tests PASS**, 0 Checkstyle/Spotless errors, clean `build/libs/firstaid-1.0.0.jar`.

**Dedicated Server Safety Check (`RULES.md` §1):** `[MATCH]` — Verified by `DedicatedServerSafetyAndAssetsTest`: zero `net.minecraft.client.*`, `org.lwjgl.*`, `GuiScreen`, `KeyBinding`, `Minecraft.getMinecraft()`, or `net.minecraftforge.client.*` references exist in `FirstAid.java`, `CommonProxy.java`, `api/**`, or `common/**`.

---

## 1. Core Damage Model: 8-Part Health, MaxHealth Cap & Lethality

| Area | Status | 1.11.2 Reference | 1.7.10 Port (`src/main`) | Details |
| --- | --- | --- | --- | --- |
| 8 body parts, IDs `1..8`, neighbor graph | `[MATCH]` | `EnumPlayerPart.java:6-79` | `EnumPlayerPart.java:5-95` | Exact IDs (`HEAD=1`..`RIGHT_FOOT=8`) and `getNeighbours()` / `getUp/Down/Left/Right` logic. (`getUp`/`getDown` also guard `id==1`/`id==8` safely.) |
| Armor slot mapping | `[EXPECTED_1710_DIFF]` | `EntityEquipmentSlot` (`HEAD/CHEST/LEGS/FEET`) | `int` index `0=BOOTS, 1=LEGGINGS, 2=CHESTPLATE, 3=HELMET` (`EnumPlayerPart.java:16-19`) | Matches `RULES.md` §2. HEAD→3, BODY/LEFT_ARM/RIGHT_ARM→2, LEFT_LEG/RIGHT_LEG→1, LEFT_FOOT/RIGHT_FOOT→0. |
| Default part `maxHealth` | `[MATCH]` | `FirstAidConfig.java:108-129` | `FirstAidConfig.java:76-96, 197-204` | `HEAD=4, LEFT_ARM=4, LEFT_LEG=4, LEFT_FOOT=4, BODY=6, RIGHT_ARM=4, RIGHT_LEG=4, RIGHT_FOOT=4` (total 34 HP, range `[2, 12]`). |
| `maxHealth` & `absorption` caps | `[MATCH]` | `DamageablePart.java:125-144` | `DamageablePart.java:163-192` | `setMaxHealth`: cap `12` if `capMaxHealth`, hard cap `128`, min `2`. `setAbsorption`: cap `4F` if `capMaxHealth`, hard cap `32F`, min `0F`. |
| `scaleMaxHealth` formula | `[MATCH]` | `PlayerDamageModel.java:133-160` | `PlayerDamageModel.java:157-184` | Exact `globalFactor = player.getMaxHealth() / 20F`, `Math.round(initialMaxHealth * globalFactor)`, odd-value even balancing with `reduced < 4` / `added < 4`. |
| `canCauseDeath` & `isDead` | `[MATCH]` (with extra config) | `PlayerDamageModel.java:61-68, 216-246` | `PlayerDamageModel.java:65-72, 281-294` | Defaults match (`HEAD=true`, `BODY=true`, all 6 limbs `false`). Extra `causeDeathHead`/`causeDeathBody` config toggles + `getCurrentHealth() <= 0F` fallback added safely (also synced in `MessageReceiveConfiguration`). |
| Vanilla health bar scaling | `[MATCH]` | `PlayerDamageModel.java:118-128` | `PlayerDamageModel.java:134-147` & `EventHandler.java:113-121` | `(currentHealth / getCurrentMaxHealth()) * player.getMaxHealth()`; 1.7.10 also clamps alive health to `>= min(0.01F, maxHealth)` to prevent premature vanilla death on float rounding. |
| `PlayerRevive` integration | `[EXPECTED_1710_DIFF]` | `com.creativemd.playerrevive.*`, `CommonUtils.getRevivalIfPossible`, `PlayerDamageModel.waitingForHelp` | Omitted | PlayerRevive does not exist on 1.7.10 (per `PORT_PLAN.md`). |
| `Totem of Undying` (`checkTotemDeathProtection`) | `[EXPECTED_1710_DIFF]` | `CommonUtils.java:42` | Omitted | Totem of Undying was added in MC 1.11. |
| `DataManagerWrapper` absorption & `HEALTH > maxHealth` intercept | `[EXPECTED_1710_DIFF]` | `DataManagerWrapper.java:24-62` | `PlayerDamageModel.syncAbsorption` | 1.7.10 lacks `EntityDataManager`; absorption is a plain float field polled per tick. Note: external `player.setHealth(> maxHealth)` full-heal intercept from `DataManagerWrapper:57-59` has no 1.7.10 equivalent. |
| **Absorption sync cap loop & dimension-change wipe** | **`[FIXED_6C]`** | `DataManagerWrapper.java:49-56` | `PlayerDamageModel.java` (`syncAbsorption`, `absorptionLoadedFromNbt`) | **Fixed (Bug #5):** Clamps `player.setAbsorptionAmount(clampedAbsorption)` after over-cap absorption sync (sends clamped packet, stops refill loop/packet spam) and preserves NBT-loaded absorption on tick 1 after `deserializeNBT` / dimension change. Locked by `CriticalAndHighRegressionTest`. |

---

## 2. Damage Overflow / Redistribution & DamageSource Dispatch

| Area | Status | 1.11.2 Reference | 1.7.10 Port (`src/main`) | Details |
| --- | --- | --- | --- | --- |
| `DamageablePart.damage` absorption-first & `notFitting` overflow | `[MATCH]` | `DamageablePart.java:57-72` | `DamageablePart.java:60-87` | Exact: `absorption` absorbs `origAmount` first, remainder reduces `currentHealth` clamped to `minHealth`, returns `notFitting`, passes `origAmount - notFitting` to debuffs. |
| `DamageDistribution.distributeDamageOnParts` & `distributeDamage` | `[MATCH]` | `DamageDistribution.java:30-73` | `DamageDistribution.java:32-89` | Shuffles parts within slot, sends `MessageReceiveDamage`, subtracts `dmgDone`, records `StatList.damageTakenStat`, flows leftover damage to next slot. |
| `StandardDamageDistribution` neighbor overflow | `[MATCH]` | `StandardDamageDistribution.java:29-42` | `StandardDamageDistribution.java:30-71` | If `rest > 0` after priority list, finds first part in last entry with neighbours, excludes already-visited parts, overflows via `PreferredDamageDistribution(neighbour)`. |
| `RandomDamageDistribution` (`NEAREST_KILL`, `NEAREST_NOKILL`, `ANY_KILL`, `ANY_NOKILL`) | `[MATCH]` | `RandomDamageDistribution.java:17-73` | `RandomDamageDistribution.java:18-78` | Exact `tryNoKill` (`minHealth = 1F` on `canCauseDeath` parts), exact `addAllRandom(startValue, up)` wrap-around indexing, exact `ANY` slot shuffling. |
| Secondary fallback overflow in `EventHandler.onLivingHurt` | `[MATCH]` | `EventHandler.java:92-96` | `EventHandler.java:104-107` | If primary distribution returns `left > 0`, redistributes `left` via `RandomDamageDistribution.NEAREST_KILL`. |
| Combat tracker & exhaustion | `[MATCH]` | `EventHandler.java:83-87` | `EventHandler.java:85-90` | Exact `player.addExhaustion(source.getHungerDamage())` and `CombatTracker.trackDamage` (`func_110142_aN().func_94547_a`). |
| **`outOfWorld` / Void instant-kill mismatch** | **`[FIXED_6C]`** | `EventHandler.java:71-78` | `EventHandler.java` (`isKillCommand`) | **Fixed (Bug #4):** Instant-kill branch now triggers ONLY when `amountToDamage >= 3.4028235E37F` (`/kill`). Normal Void (`DamageSource.outOfWorld`, 4F) distributes via `NEAREST_KILL`. Locked by `CriticalAndHighRegressionTest`. |
| **`"drown"`, `"inWall"`, `"suffocate"` distribution** | **`[FIXED_6C]`** | `RegistryManager.java:56-57` | `RegistryManager.java` | **Fixed (Bug #3):** `"drown"`, `"inWall"`, and `"suffocate"` now bind to `RandomDamageDistribution.ANY_NOKILL` (`bindDamageSourceRandom(..., false, true)`). Locked by `CriticalAndHighRegressionTest`. |
| **`"starve"` priority table & EnviroMine sources** | **`[FIXED_6C]` / `[EXPECTED_1710_DIFF]`** | `RegistryManager.java:51-53` | `RegistryManager.java` | **Fixed (Bug #12):** `"starve"` now binds to `[BODY]` only (matching 1.11.2). EnviroMine sources (`dehydration`, `thirst`, `heatstroke`, `hypothermia`, `frostbite`) intentionally preserved as `[EXPECTED_1710_DIFF]`. Locked by `ArmorAndDispatchTest`. |
| **Projectile dispatch order** | **`[FIXED_6C]`** | `EventHandler.java:90`, `ProjectileHelper.java` | `EventHandler.java`, `FirstAidRegistryImpl.getExplicitDamageDistribution` | **Fixed (Bug #11):** Checks explicit bindings in `FirstAidRegistryImpl` first; falls back to `ProjectileHelper` only for unbound projectiles. Locked by `ArmorAndDispatchTest`. |
| `"fall"`, `"hotFloor"`, `"anvil"`, `"magic"`, unknown/mod `DamageSource` | `[MATCH]` | `RegistryManager.java:41-55`, `FirstAidRegistryImpl.java:189-194` | `RegistryManager.java:41-55, 75`, `FirstAidRegistryImpl.java:200-209` | `"fall"`/`"hotFloor"` → `[FEET, LEGS]`; `"anvil"` → `[HEAD]`; `"magic"` → `ANY_KILL`; melee/fire/explosion/unknown → `NEAREST_KILL`. Null-safe for custom `DamageSource` / null `damageType` (`RULES.md` §3). |
| `ProjectileHelper` AABB thresholds | `[MATCH]` | `ProjectileHelper.java:12-33` | `ProjectileHelper.java:13-42` | Exact Y-bands (`HEAD 1.5..2.0`, `MAIN 0.8..1.5`, `LEG 0.4..0.8`, `FEET 0.0..0.4`). Uses `toTest.boundingBox.minY` (safe for 1.7.10 client eye-height `posY`). |

---

## 3. Local Armor, Enchantments, Potions & Durability

| Area | Status | 1.11.2 Reference | 1.7.10 Port (`src/main`) | Details |
| --- | --- | --- | --- | --- |
| Slot armor multipliers (`getModifier`) | `[MATCH]` | `ArmorUtils.java:25-37` | `ArmorUtils.java:20-32` | Exact: `CHEST=2.5F`, `LEGS=3.0F`, `BOOTS/HELMET=6.5F`, plus `+0.5` when `totalArmor > 0`. |
| Vanilla 1.7.10 armor reduction formula (no `toughness` / `CombatRules`) | `[EXPECTED_1710_DIFF]` | `CombatRules.getDamageAfterAbsorb(dmg, totalArmor, totalToughness)` (`ArmorUtils.java:87`) | `damage * (25.0 - min(20.0, totalArmor)) / 25.0` (`ArmorUtils.java:68, 76`) | 1.7.10 has no armor toughness or `CombatRules`. Scaling diamond pieces (`3*6.5+0.5=20`, `8*2.5+0.5=20`, `6*3+0.5=18.5`) yields 74–80% reduction, matching 1.7.10 vanilla protection curves. |
| **Armor durability damage** | **`[FIXED_6C]`** | `ArmorUtils.java:84-86` | `ArmorUtils.java` | **Fixed (Bug #7):** Vanilla armor durability wear now uses `(int) Math.max(1.0F, (float) damage)` (matching 1.11.2). Locked by `ArmorAndDispatchTest`. |
| **`ISpecialArmor` null-safety & ratio cap** | **`[FIXED_6C]`** | `ArmorUtils.java:51-82` | `ArmorUtils.java` | **Fixed (Bug #7):** Null-checks `specialArmor.getProperties(...)` before `.copy()` and caps scaled absorption ratio to `[0.0, 0.8]` (matching vanilla 80% armor cap). Locked by `ArmorAndDispatchTest`. |
| Global potion modifier (`Potion.resistance`) | `[MATCH]` | `ArmorUtils.java:96-111` | `ArmorUtils.java:83-98` | Exact: skips `isDamageAbsolute()`, skips `DamageSource.outOfWorld`, reduces by `damage * (25 - (amp + 1) * 5) / 25.0F`, clamped `>= 0F`. |
| Enchantment modifiers (Protection / Feather Falling / Fire / Blast / Projectile) | `[MATCH]` (with 1.7.10 EPF note) | `ArmorUtils.java:116-123` | `ArmorUtils.java:100-119` | Uses `EnchantmentHelper.getEnchantmentModifierDamage(new ItemStack[]{stack}, source)`, `k *= 4`, cap `20`, `damage * (25 - k) / 25.0F`. Also adds `source.isDamageAbsolute()` guard (matches vanilla 1.7.10 `applyPotionDamageCalculations`). Note: 1.7.10 `EnchantmentHelper` randomizes EPF 50–100% internally (`[EXPECTED_1710_DIFF]`), averaging to exact 1.11.2 reduction (e.g., Prot IV averages 64%, FF IV caps at 80%). |

---

## 4. Healing (`PartHealer`, Bandage, Plaster, Morphine & External Healing)

| Area | Status | 1.11.2 Reference | 1.7.10 Port (`src/main`) | Details |
| --- | --- | --- | --- | --- |
| `PartHealer` tick / progress / completion | `[MATCH]` | `PartHealer.java:10-47`, `DamageablePart.java:76-82` | `PartHealer.java:14-52`, `DamageablePart.java:91-98` | Exact: `ticksPassed++`, when `>= ticksPerHeal` resets to 0, increments `heals`, returns `true` → `heal(1F, player, !world.isRemote)`; clears `activeHealer` when `heals >= maxHeal`. Neither 1.11.2 nor 1.7.10 cancels `activeHealer` on damage taken or when reaching full health. |
| `Bandage` & `Plaster` healing parameters | `[MATCH]` | `RegistryManager.java:37-38` | `RegistryManager.java:37-38` | Exact: Bandage = `PartHealer(18 * 20, 4, stack)`, applyTime `2500ms`; Plaster = `PartHealer(22 * 20, 2, stack)`, applyTime `3000ms`. Max stack size `16`. |
| `Morphine` duration & debuff suppression | `[MATCH]` | `PlayerDamageModel.java:169-179`, `DamageDistribution.java:39` | `PlayerDamageModel.java:195-207, 229-231`, `DamageDistribution.java:45` | Exact duration: `(rand.nextInt(5) * 20 * 15) + 20 * 210` (4200–5400 ticks = 3:30–4:30). Suppresses both constant debuffs (`tickDebuffs = morphineTicksLeft == 0`) and on-hit debuffs (`applyDebuff = damageModel.getMorphineTicks() == 0`). Use duration = `40` ticks. |
| **`ItemMorphine.getItemUseAction` animation** | **`[FIXED_6C]`** | `ItemMorphine.java:43` (`EnumAction.EAT`) | `ItemMorphine.java` (`EnumAction.eat`) | **Fixed (Bug #13):** Returns `EnumAction.eat` matching 1.11.2. Locked by `DebuffAndConfigTest`. |
| `ItemMorphine.onEaten` server sync & creative guard | `[MATCH]` (improved) | `ItemMorphine.java:31-38` | `ItemMorphine.java:25-41` | 1.7.10 applies morphine server-side + sends `MessageResync` (prevents client/server RNG desync) and respects creative mode. |
| `HealthDistribution` (external healing & sleep healing) | `[MATCH]` | `HealthDistribution.java:26-61`, `PlayerDamageModel.java:162-167`, `EventHandler.java:183-199` | `HealthDistribution.java:29-71`, `PlayerDamageModel.java:186-193`, `EventHandler.java:126-173` | Exact sorting by `maxHealth - currentHealth` ascending, progressive `health / (7F - i)` split, `10000F` rounding, `FoodStats` stacktrace detection, `naturalRegenMultiplier=0.5`, `otherRegenMultiplier=0.75`, `sleepHealing=1.0F` via `worldServer.areAllPlayersAsleep()`. |
| **`onWorldLoad` `naturalRegeneration` gamerule** | **`[FIXED_6C]`** | `EventHandler.java:213-217` | `EventHandler.java` | **Fixed (Bug #8):** Always sets `naturalRegeneration` gamerule to `Boolean.toString(FirstAidConfig.externalHealing.allowNaturalRegeneration)` (both `"true"` and `"false"`). Locked by `DebuffAndConfigTest`. |
| **Bandage & Plaster crafting recipes** | **`[FIXED_6C]`** | `FirstAid.java:90-105` | `FirstAidItems.java` | **Fixed (Bug #1):** Replaced nonexistent 1.7.10 `"string"` OreDict with `Items.string` for both `BANDAGE` and `PLASTER` `ShapedOreRecipe`s. Locked by `CriticalAndHighRegressionTest`. |

---

## 5. Debuffs (Thresholds, Amplifiers, Durations, Sounds & Registry)

| Debuff | Slot | Type | Status | Thresholds & Levels (1.11.2 vs 1.7.10) |
| --- | --- | --- | --- | --- |
| Blindness (`Potion.blindness`) | `HEAD` | On-Hit (+ `heartbeat` sound) | `[MATCH]` | `damage >= 2F` → `160` ticks (8s); `damage >= 1F` → `80` ticks (4s). Amp `0`. Sends `MessagePlayHurtSound("firstaid:debuff.heartbeat", maxDuration)`. |
| Nausea (`Potion.confusion`) | `HEAD` | On-Hit | `[MATCH]` | `damage >= 3F` → `320` ticks (16s); `damage >= 2F` → `240` ticks (12s). Amp `0`. |
| Nausea (`Potion.confusion`) | `BODY` | On-Hit | `[MATCH]` | `damage >= 4F` → `320` ticks (16s); `damage >= 2F` → `160` ticks (8s). Amp `0`. |
| Weakness (`Potion.weakness`) | `BODY` | Constant | `[MATCH]` | `< 0.25` → amp `1` (Weakness II); `< 0.50` → amp `0` (Weakness I). Refreshed for `240` ticks every `200` ticks. |
| Mining Fatigue (`Potion.digSlowdown`) | `ARMS` (Shared) | Constant | `[MATCH]` | `< 0.25` → amp `2` (III); `< 0.50` → amp `1` (II); `< 0.75` → amp `0` (I). Avg ratio across `LEFT_ARM` + `RIGHT_ARM`. |
| Slowness (`Potion.moveSlowdown`) | `LEGS_AND_FEET` (Shared) | Constant | `[MATCH]` | `< 0.35` → amp `2` (III); `< 0.60` → amp `1` (II); `< 0.80` → amp `0` (I). Avg ratio across both legs & both feet. |

Additional Debuff & Registry Findings:
- `[MATCH]` (improved) `FirstAidRegistryImpl.getDebuffs()` + `IDebuff.copy()` (`ConstantDebuff.copy()`, `SharedDebuff.copy()`): Gives each player isolated debuff state (fixes 1.11.2 multiplayer shared-state bug). `SharedDebuff` also fixes `damage`/`healingDone` integer truncation by using `float`.
- `[EXPECTED_1710_DIFF]` `PotionEffect(effect.id, duration, amp, false)`: 1.7.10 lacks the 5th `showParticles` boolean parameter (`new PotionEffect(effect, dur, amp, false, false)` in 1.11.2).
- `[EXPECTED_1710_DIFF]` `AbstractDebuff.resolvePotion(String)`: Maps 1.11.2 string registry names (`blindness`, `nausea`, `weakness`, `mining_fatigue`, `slowness`, plus fallback scan of `Potion.potionTypes`) to 1.7.10 `Potion` singletons.
- **`[FIXED_6C]`** **Registry finalized in `FMLLoadCompleteEvent` (Bug #10):** Moved `RegistryManager.finalizeRegistries()` out of `CommonProxy.postInit()` into `FirstAid.loadComplete(FMLLoadCompleteEvent)` → `CommonProxy.loadComplete(...)` so third-party mods can register in `postInit`. Locked by `ArmorAndDispatchTest`.
- **`[FIXED_6C]`** **Debuff condition arrays exposed in `firstaid.cfg`:** `FirstAidConfig.loadValues()` now loads and saves all 6 `ConditionOnHit` (`damageTaken`, `debuffLength`) and `ConditionConstant` (`healthPercentageLeft`, `debuffStrength`) arrays. Locked by `DebuffAndConfigTest`.

---

## 6. Persistence (NBT, `PlayerEvent.Clone`) & Networking (`IMessage`)

| Area | Status | 1.11.2 Reference | 1.7.10 Port (`src/main`) | Details |
| --- | --- | --- | --- | --- |
| `IExtendedEntityProperties` replacing Capabilities | `[EXPECTED_1710_DIFF]` | `CapProvider`, `CapabilityExtendedHealthSystem` | `PlayerDamageModelProperties` (`"firstaid:damageModel"`), `PlayerDataManager` | Registered on `EntityEvent.EntityConstructing` (excluding `FakePlayer`). `saveNBTData` / `loadNBTData` wrap `damageModel.serializeNBT()` / `deserializeNBT()`. |
| `PlayerEvent.Clone` (death vs dimension change) | `[MATCH]` | Vanilla capability drop on death + `PlayerChangedDimensionEvent` resync | `EventHandler.onPlayerClone`, `PlayerDamageModelProperties.copyFrom`, `onPlayerRespawn`, `onPlayerChangedDimension` | `wasDeath=true` creates fresh full-health model preserving `hasTutorial`; `wasDeath=false` copies full NBT state; both respawn & dimension change send `MessageResync`. |
| **Empty/missing part tag in `PlayerDamageModel.deserializeNBT`** | **`[FIXED_6C]`** | `PlayerDamageModel.java:94-101` (`(NBTTagCompound) nbt.getTag(...)`) | `PlayerDamageModel.java` (`nbt.hasKey(..., TAG_COMPOUND)`) | **Fixed (Bug #6):** Guards all 8 part keys with `nbt.hasKey(key, Constants.NBT.TAG_COMPOUND)` so empty/partial NBT preserves existing/default HP instead of zeroing into a death loop. Locked by `CriticalAndHighRegressionTest`. |
| Legacy `< 1.4.3` `"healingItem"` byte NBT migration | `[EXPECTED_1710_DIFF]` | `DamageablePart.java:109-110` | Omitted (`DamageablePart.java:138`) | Legacy 1.11.2 save migration unnecessary for fresh 1.7.10 worlds. |
| `MessageAddHealth` | `[MATCH]` | `MessageAddHealth.java` | `MessageAddHealth.java` + `ClientProxy.handleAddHealth` | Exact 8 floats payload; server-safe proxy delegation. |
| `MessageApplyAbsorption` | `[MATCH]` | `MessageApplyAbsorption.java` | `MessageApplyAbsorption.java` + `ClientProxy.handleApplyAbsorption` | Exact 1 float payload; server-safe proxy delegation. |
| **`MessageApplyHealingItem` / `PartHealer` last-item copy** | **`[FIXED_6C]`** | `MessageApplyHealingItem.java` | `PartHealer.java`, `MessageApplyHealingItem.java` | **Fixed (Bug #2):** Both `PartHealer` constructor and `MessageApplyHealingItem.Handler` clone `ItemStack` (`stackSize >= 1`) before inventory decrement, so the last Bandage/Plaster survives `serializeNBT` -> `deserializeNBT` and `MessageResync` 100%. Locked by `CriticalAndHighRegressionTest`. |
| `MessageClientUpdate` | `[MATCH]` | `MessageClientUpdate.java` | `MessageClientUpdate.java` | Exact `TUTORIAL_COMPLETE` / `REQUEST_REFRESH` enum byte + bounds check. |
| `MessagePlayHurtSound` | `[EXPECTED_1710_DIFF]` | `SoundEvent` registry entry + `int duration` | UTF-8 `String soundName` + `int duration` | Matches `RULES.md` §2; server-safe proxy delegation. |
| **`MessageReceiveConfiguration` null `mc.thePlayer` queue** | **`[FIXED_6C]`** | `MessageReceiveConfiguration.java:98-115` | `ClientConfigurationHandler.java`, `ClientProxy.java`, `ClientEventHandler.java`, `CommonProxy.java` | **Fixed (Bug #9):** Queues received `damageModel` in `ClientConfigurationHandler` when `mc.thePlayer == null` and flushes it on client tick once `mc.thePlayer != null`; cleared on server disconnect. Removed premature `FirstAid.initServerConfig()` from `CommonProxy.preInit()`. Locked by `NetworkAndClientQueueTest`. |
| `MessageReceiveDamage` | `[MATCH]` | `MessageReceiveDamage.java` | `MessageReceiveDamage.java` + `ClientProxy.handleReceiveDamage` | Exact `(part.id, damageAmount, minHealth)` payload; server-safe proxy delegation. |
| `MessageResync` | `[MATCH]` | `MessageResync.java` | `MessageResync.java` + `ClientProxy.handleResync` | Exact `NBTTagCompound` payload; server-safe proxy delegation. |

---

## 7. Client HUD, GUI, Audio & Events

| Area | Status | 1.11.2 Reference | 1.7.10 Port (`src/main`) | Details |
| --- | --- | --- | --- | --- |
| `HUDHandler` layout, positions `0..3`, scale, F3/Chat hide | `[MATCH]` | `HUDHandler.java:27-99` | `HUDHandler.java:29-148` | Exact positioning, `maxLength * 5 + 6` spacing, `displayHealthAsNumber`, `heartThreshold`. Uses `GL11` with `try/finally` restoration of blend, lighting, color (`1,1,1,1`), and `Gui.icons` for Angelica safety (`[EXPECTED_1710_DIFF]`). |
| `HealthRenderUtils` & `FlashStateManager` | `[MATCH]` | `HealthRenderUtils.java`, `FlashStateManager.java` | `HealthRenderUtils.java`, `FlashStateManager.java` | Exact heart UV coords (`16/25`, `52/61`, `160/169`, `yTexture=45/0`), 2-line wrapping (`allowSecondLine`), flash timing (`150ms`, 8 states), regen bounce (`mc.ingameGUI.getUpdateCounter()`), low-HP shake (`< 1.25F`). Clean GL state restoration (`[EXPECTED_1710_DIFF]`). |
| `GuiHealthScreen` & `GuiHoldButton` | `[MATCH]` | `GuiHealthScreen.java`, `GuiHoldButton.java` | `GuiHealthScreen.java`, `GuiHoldButton.java` | Exact button coords, hold-timer badge (`169` UV, `22x24`), morphine countdown, sleep-heal bed icon & tooltip, debug `resync` button, player model rendering (`GuiInventory.func_147046_a`). Float text-scale division fixes 1.11.2 integer division bug. (`EnumHand` → `applyMode` is `[EXPECTED_1710_DIFF]`.) |
| `DebuffTimedSound` | `[EXPECTED_1710_DIFF]` | `ITickableSound` + `SoundEvent` | `MovingSound` + `ResourceLocation(String)` | Matches volume multiplier (`1.25F`), max duration (`15*20`), fade-out (`minusPerTick`, floor `0.15F`), `AttenuationType.NONE`, stop-on-death. |
| **Continuous low-health heartbeat config toggle** | **`[FIXED_6C]`** | Not in 1.11.2 | `FirstAidConfig.enableLowHealthHeartbeat` (default `false`), `ClientEventHandler.java` | **Fixed (Bug #14):** Gated behind `FirstAidConfig.enableLowHealthHeartbeat` (defaults to `false` for 1.11.2 parity). Locked by `DebuffAndConfigTest`. |
| `EventCalendar` & `ItemTooltipEvent` | `[MATCH]` | `EventCalendar.java`, `ClientEventHandler.java:85-96` | `EventCalendar.java`, `ClientEventHandler.java:118-135` | Exact dates (`1/1`, `14/2`, `1/4`, `31/10`, `25/12`), `firstaid.disableEasterEgg` prop, Morphine (`"3:30-4:30"`) and Healer tooltips. |
| `ClientDisconnectionFromServerEvent` cleanup | `[EXPECTED_1710_DIFF]` (improvement) | Not in 1.11.2 | `ClientEventHandler.java:146-153` | Cleanly resets `activeSounds`, `HealthRenderUtils`, `GuiHealthScreen`, `activeDamageConfig`/`activeHealingConfig`, and pending client config queue on server disconnect. |
| **`GuiTutorial`, `TextWrapper`, `TutorialAction`** | **`[DEFERRED]`** | `client/tutorial/*.java`, `ClientEventHandler.java:56-60` | Deferred | Intentionally deferred; not required for 1.7.10 gameplay/server parity. |

---

## 8. Commands, Loot, Mod Compat, Easter Eggs & Resources

| Area | Status | 1.11.2 Reference | 1.7.10 Port (`src/main`) | Details |
| --- | --- | --- | --- | --- |
| **`DebugDamageCommand` (`/damagePlayerPart`)** | **`[FIXED_6C]`** | `DebugDamageCommand.java`, `FirstAid.java:147-152` | `DebugDamageCommand.java`, `CommonProxy.serverStarting` | Implemented `/damagePlayerPart <part> <damage> [debuff]` with tab completion and registered in `FMLServerStartingEvent`. |
| **Chest loot injection (`ChestGenHooks`)** | **`[FIXED_6C]`** | `EventHandler.java:143-164` (`LootTableLoadEvent`) | `FirstAidItems.registerLoot()` (`ChestGenHooks`) | Implemented Bandage (1–3), Plaster (1–5), Morphine (1–2) loot injection for Bonus Chest (`8/16/4`), Stronghold Corridor, Stronghold Crossing, and Mineshaft Corridor (`20/24/8`). |
| **iChun Bandage crafting Easter egg** | **`[DEFERRED]`** | `EventHandler.java:133-140` (`ItemCraftedEvent`) | Deferred | Cosmetic author Easter egg intentionally deferred. |
| **`MorpheusHelper` sleep-healing integration** | **`[DEFERRED]`** | `MorpheusHelper.java`, `FirstAid.java:124-127` | Deferred | Optional third-party Morpheus integration intentionally deferred. |
| **`api/package-info.java` (`@API` annotation)** | **`[FIXED_6C]`** | `api/package-info.java` | `api/package-info.java` | Added `@cpw.mods.fml.common.API(apiVersion = "7", provides = "FirstAid API", owner = "firstaid")`. |
| Deprecated `EnumHealingType` & deprecated `FirstAidRegistry` overloads | `[EXPECTED_1710_DIFF]` | `EnumHealingType.java`, `FirstAidRegistry.java:62,106,112,134` | Omitted | Marked `@Deprecated` for removal in 1.11.2; no 1.7.10 addons depend on legacy 1.11.2 methods. |
| Language files (`en_US`, `de_DE`, `zh_CN`) | `[MATCH]` | `lang/{en_us,de_de,zh_cn}.lang` | `lang/{en_US,de_DE,zh_CN}.lang` | 100% byte-for-byte identical (`diff` empty); renamed to 1.7.10 locale casing (`[EXPECTED_1710_DIFF]`). All 77 keys present. |
| Textures (`show_wounds.png`, `bandage.png`, `plaster.png`, `morphine.png`) & `heartbeat.ogg` | `[MATCH]` | `assets/firstaid/{textures,sounds}/*` | `assets/firstaid/{textures,sounds}/*` | 100% identical SHA-256 checksums across all 5 binary assets. |
| `sounds.json` | `[EXPECTED_1710_DIFF]` | `sounds.json` (`subtitle` field) | `sounds.json` (`"category": "player"`, no `subtitle`) | Proper 1.7.10 `SoundHandler` format (1.7.10 has no subtitles; requires `"category"`). |
| Item JSON models (`models/item/*.json`), recipe JSONs (`recipes/*.json`), `firstaid_at.cfg` | `[EXPECTED_1710_DIFF]` | 1.11.2 resource loaders & AT | `Item.setTextureName`, `GameRegistry.addRecipe`, no AT needed | 1.7.10 uses `setTextureName` and code recipes; `GuiIngame.getUpdateCounter()` and `GuiButton.func_146115_a()` are public in 1.7.10 so no AT is needed. |
| `mcmod.info` & `LICENSE` | `[MATCH]` | `mcmod.info` | `mcmod.info`, `LICENSE` | Valid Forge 1.7.10 metadata with RetroFuturaGradle placeholders. (`pack.mcmeta` omitted — optional for Forge mods in 1.7.10.) |

---

## 9. Phase 6B & 6C Resolution Status

### `[BUG_OR_MISMATCH]` — All 14 Closed (`[FIXED_6C]`)
1. ~~**[CRITICAL] `FirstAidItems.registerRecipes()`:**~~ `[FIXED_6C]` — Replaced `"string"` OreDict with `Items.string`.
2. ~~**[CRITICAL] `MessageApplyHealingItem` / `PartHealer`:**~~ `[FIXED_6C]` — Cloned `ItemStack` (`stackSize >= 1`) in `PartHealer` and `MessageApplyHealingItem.Handler` before inventory decrement.
3. ~~**[HIGH] `RegistryManager.registerDefaults()`:**~~ `[FIXED_6C]` — Bound `"drown"`, `"inWall"`, `"suffocate"` to `RandomDamageDistribution.ANY_NOKILL`.
4. ~~**[HIGH] `EventHandler.onLivingHurt()`:**~~ `[FIXED_6C]` — Restricted instant-kill to `amountToDamage >= 3.4028235E37F` (`/kill`); normal Void distributes normally.
5. ~~**[HIGH] `PlayerDamageModel.syncAbsorption()`:**~~ `[FIXED_6C]` — Clamps vanilla absorption back to model cap (no refill loop/packet spam) and preserves NBT-loaded absorption on tick 1 after `deserializeNBT` / clone.
6. ~~**[HIGH] `PlayerDamageModel.deserializeNBT()`:**~~ `[FIXED_6C]` — Guarded all 8 part keys with `nbt.hasKey(key, Constants.NBT.TAG_COMPOUND)`. Also added `Float.NaN` guards in `DamageablePart`.
7. ~~**[MEDIUM] `ArmorUtils.applyArmor()`:**~~ `[FIXED_6C]` — Fixed vanilla armor durability damage to `(int) Math.max(1.0F, (float) damage)`, null-checked `ISpecialArmor.getProperties(...)`, and capped scaled ratio at `0.8D`.
8. ~~**[MEDIUM] `EventHandler.onWorldLoad()`:**~~ `[FIXED_6C]` — Always sets `naturalRegeneration` gamerule to `Boolean.toString(allowNaturalRegeneration)`.
9. ~~**[MEDIUM] `ClientProxy.handleReceiveConfiguration()`:**~~ `[FIXED_6C]` — Extracted `ClientConfigurationHandler` with pending model queue flushed once `mc.thePlayer != null`, and removed premature `initServerConfig()` from `CommonProxy.preInit()`.
10. ~~**[MEDIUM] `CommonProxy.postInit()` → `FMLLoadCompleteEvent`:**~~ `[FIXED_6C]` — Moved `RegistryManager.finalizeRegistries()` to `FirstAid.loadComplete(FMLLoadCompleteEvent)`.
11. ~~**[MEDIUM] `EventHandler.onLivingHurt()` projectile dispatch:**~~ `[FIXED_6C]` — Checks explicit `FirstAidRegistryImpl` binding first, using `ProjectileHelper` as fallback for unbound projectiles.
12. ~~**[LOW] `RegistryManager.registerDefaults()`:**~~ `[FIXED_6C]` — Aligned `"starve"` to `[BODY]` only, `"suffocate"` to `ANY_NOKILL`, and kept EnviroMine mappings (`dehydration`, `thirst`, `heatstroke`, `hypothermia`, `frostbite`) as `[EXPECTED_1710_DIFF]`.
13. ~~**[LOW] `ItemMorphine.getItemUseAction()`:**~~ `[FIXED_6C]` — Changed `EnumAction.drink` → `EnumAction.eat`.
14. ~~**[LOW] `ClientEventHandler.onClientTick()`:**~~ `[FIXED_6C]` — Gated continuous low-HP heartbeat behind `FirstAidConfig.enableLowHealthHeartbeat` (default `false`).

### `[MISSING]` — 4 Implemented (`[FIXED_6C]`), 3 Deferred (`[DEFERRED]`)
1. `[FIXED_6C]` **`DebugDamageCommand`** (`/damagePlayerPart <part> <damage> [debuff]`) registered in `FMLServerStartingEvent`.
2. `[FIXED_6C]` **Chest Loot Injection** via `ChestGenHooks` (`BONUS_CHEST`, `STRONGHOLD_CORRIDOR`, `STRONGHOLD_CROSSING`, `MINESHAFT_CORRIDOR`).
3. `[FIXED_6C]` **Config exposure for debuff conditions** (`ConditionOnHit` / `ConditionConstant` arrays loaded & saved in `firstaid.cfg`).
4. `[FIXED_6C]` **`api/package-info.java`** (`@cpw.mods.fml.common.API`).
5. `[DEFERRED]` **Tutorial GUI** (`GuiTutorial`, `TextWrapper`, `TutorialAction`).
6. `[DEFERRED]` **iChun Bandage crafting Easter egg** (`PlayerEvent.ItemCraftedEvent`).
7. `[DEFERRED]` **`MorpheusHelper`** (optional soft-compat).
