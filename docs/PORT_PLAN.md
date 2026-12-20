# PORT_PLAN.md — FirstAid (1.11.2 → 1.7.10)

Comprehensive porting plan generated from scanning `ref/FirstAid-1.11.2/src/main` (65 Java files + 14 resource files).

## 1. Mandatory 1.11.2 → 1.7.10 API Replacement Matrix

| 1.11.2 API / Pattern | 1.7.10 Replacement | Affected Areas |
| --- | --- | --- |
| `Capabilities` (`ICapabilityProvider`, `CapabilityManager`, `AttachCapabilitiesEvent`) | `IExtendedEntityProperties` + `EntityEvent.EntityConstructing` + `PlayerEvent.Clone` + NBT persistence | `CapabilityExtendedHealthSystem`, `CapProvider`, `PlayerDataManager`, `EventHandler` |
| `EntityEquipmentSlot` (`HEAD`, `CHEST`, `LEGS`, `FEET`) | Armor slot index: `0 = boots`, `1 = leggings`, `2 = chestplate`, `3 = helmet` via `player.getCurrentArmor(int)` / `player.inventory.armorInventory[slot]` | `EnumPlayerPart`, `ArmorUtils`, `DamageDistribution`, `RandomDamageDistribution`, `StandardDamageDistribution`, `PreferredDamageDistribution`, `ProjectileHelper` |
| `SoundEvents` / `GameRegistry.register(SoundEvent)` | Resource string `"firstaid:debuff.heartbeat"` + `assets/firstaid/sounds.json` with `"category": "player"` | `EventHandler`, `DebuffTimedSound`, `OnHitDebuff`, `MessagePlayHurtSound`, `IDebuffBuilder`, `DebuffBuilder` |
| `ItemStack.EMPTY` / `stack.isEmpty()` | Safe `null` checks (`stack == null` / `stack != null && stack.stackSize > 0`) | `ArmorUtils`, `ItemHealing`, `ItemMorphine`, `MessageApplyHealingItem`, `EventHandler` |
| `EnumHand` / `player.getHeldItem(hand)` / `ActionResult<ItemStack>` | `player.getCurrentEquippedItem()` / `onItemRightClick(ItemStack, World, EntityPlayer)` returning `ItemStack` | `ItemHealing`, `ItemMorphine`, `CommonProxy`, `ClientProxy`, `GuiHealthScreen`, `MessageApplyHealingItem` |
| `@Config` annotation & `ConfigManager.sync` | Forge 1.7.10 `net.minecraftforge.common.config.Configuration` + `ConfigChangedEvent.OnConfigChangedEvent` | `FirstAidConfig` (`Config`), `EventHandler`, `MessageReceiveConfiguration` |
| `EntityDataManager` (`DataManagerWrapper`) | Track/sync `EntityPlayer.getAbsorptionAmount()` / `setAbsorptionAmount(float)` in `PlayerTickEvent` (1.7.10 has no `EntityDataManager`; absorption is a plain `float` field) | `DataManagerWrapper` (replaced), `PlayerDataManager`, `EventHandler` |
| Dual Event Buses & Static `@SubscribeEvent` | Register handler **instances** on `MinecraftForge.EVENT_BUS` (entity/world/render events) and `FMLCommonHandler.instance().bus()` (`TickEvent`, `PlayerEvent.PlayerLoggedInEvent`, `ItemCraftedEvent`, `ConfigChangedEvent`) | `FirstAid`, `EventHandler`, `ClientEventHandler`, `ClientProxy` |
| `ArmorUtils` (`armor.toughness`, `CombatRules.getDamageAfterAbsorb`) | 1.7.10 armor reduction (`armor.damageReduceAmount`, `(25 - armor) / 25.0F`), `ISpecialArmor.ArmorProperties` (`AbsorbRatio`, `AbsorbMax`), `EnchantmentHelper.getEnchantmentModifierDamage(ItemStack[], DamageSource)` | `ArmorUtils` |
| `LootTableLoadEvent` | `ChestGenHooks.addItem(category, new WeightedRandomChestContent(...))` | `EventHandler` |
| `ModelLoader.setCustomModelResourceLocation` & JSON item models | `Item.setTextureName("firstaid:<name>")` using `assets/firstaid/textures/items/*.png` | `FirstAidItems`, `ClientProxy` |
| `GlStateManager` | `org.lwjgl.opengl.GL11` with explicit state restoration (`GL11.glColor4f(1F, 1F, 1F, 1F)`, blend, lighting) for **Angelica** compatibility | `HUDHandler`, `HealthRenderUtils`, `GuiHealthScreen`, `GuiHoldButton`, `GuiTutorial` |
| `ITextComponent` / `TextComponentTranslation` | `IChatComponent` / `ChatComponentTranslation` / `ChatComponentText` | `DebugDamageCommand`, `EventHandler`, `CommonUtils` |
| `MobEffects` / `Potion` | `Potion.blindness`, `Potion.confusion`, `Potion.weakness`, `Potion.digSlowdown`, `Potion.moveSlowdown`, `Potion.resistance` (ID-based `PotionEffect`) | `AbstractDebuff`, `ConstantDebuff`, `OnHitDebuff`, `RegistryManager`, `ArmorUtils` |
| `NonNullList` / `ShapelessRecipes` | `GameRegistry.addShapelessRecipe` / `GameRegistry.addRecipe(new ShapedOreRecipe(...))` | `FirstAid` |
| `KeyConflictContext` | `new KeyBinding("keybinds.show_wounds", Keyboard.KEY_H, FirstAid.NAME)` | `ClientProxy` |
| `PlayerRevive` (`com.creativemd.playerrevive.*`) | **Skip / N/A** — 1.11.2+ mod; remove bundled stubs and dead compatibility hooks | `com.creativemd.playerrevive.api.*`, `CommonUtils`, `PlayerDamageModel` |
| Custom `DamageSource` safety | Null-check `DamageSource` and `source.damageType` with safe fallback for **EnviroMine**, **Lycanites Mobs**, **Glenn's Gases**, etc. | `EventHandler`, `FirstAidRegistryImpl`, `DamageDistribution` |

---

## 2. Complete Class Inventory (`ref/FirstAid-1.11.2/src/main/java`)

### 2.1 Root & Core Entrypoints (12 files)
| 1.11.2 Class | Target Phase | Status / 1.7.10 Port Notes |
| --- | --- | --- |
| `ichttt.mods.firstaid.FirstAid` | Phase 1 (skeleton) → 2–5 | Base `@Mod` created in Phase 1; add recipes, networking, registry, commands in later phases. |
| `ichttt.mods.firstaid.common.IProxy` | Phase 1 | Replaced by `CommonProxy` base class + `@SideOnly(Side.CLIENT) ClientProxy extends CommonProxy`. |
| `ichttt.mods.firstaid.server.ServerProxy` | Phase 1 | Merged into `CommonProxy` (Dedicated Server safe). |
| `ichttt.mods.firstaid.client.ClientProxy` | Phase 1 → 5 | `@SideOnly(Side.CLIENT)` subclass; register keybinds, `ClientEventHandler`, resource reload listener; drop `ModelLoader` & `KeyConflictContext`. |
| `ichttt.mods.firstaid.common.FirstAidConfig` | Phase 1 → 2 | Replaced `@Config` annotations with Forge 1.7.10 `Configuration` in `Config.java` / `FirstAidConfig.java`. |
| `ichttt.mods.firstaid.common.EventHandler` | Phase 3–4 | Split registration across `MinecraftForge.EVENT_BUS` and `FMLCommonHandler.instance().bus()`, non-static methods, `IExtendedEntityProperties`, `ChestGenHooks`, null-safe `DamageSource`. |
| `ichttt.mods.firstaid.common.DataManagerWrapper` | Phase 3 | **Replace:** 1.7.10 has no `EntityDataManager`; sync `player.getAbsorptionAmount()` and max-health clamps in `PlayerTickEvent`. |
| `ichttt.mods.firstaid.common.DebugDamageCommand` | Phase 4 | Update `CommandBase` 1.7.10 signatures (`processCommand`, `getCommandUsage`, `ChatComponentText`). |

### 2.2 Public API (`ichttt.mods.firstaid.api.*`) (13 files)
| 1.11.2 Class | Target Phase | Status / 1.7.10 Port Notes |
| --- | --- | --- |
| `api.CapabilityExtendedHealthSystem` | Phase 2 | **Replace** with `IExtendedEntityProperties` helper/identifier (e.g., `FirstAidExtendedProperties`). |
| `api.FirstAidRegistry` | Phase 2 | Replace `EntityEquipmentSlot` / `SoundEvent` references with `int` armor slot / `String` sound name. |
| `api.IDamageDistribution` | Phase 2 | Direct port; ensure `DamageSource` null-safety. |
| `api.package-info` | Phase 2 | Update `@API` annotation for 1.7.10 (`cpw.mods.fml.common.API`). |
| `api.damagesystem.AbstractDamageablePart` | Phase 2 | Direct port (Java 8, NBT read/write). |
| `api.damagesystem.AbstractPartHealer` | Phase 2 | Replace `ItemStack.EMPTY` checks with `null` checks. |
| `api.damagesystem.AbstractPlayerDamageModel` | Phase 2 | Direct port; `Iterable<AbstractDamageablePart>`, NBT read/write. |
| `api.debuff.IDebuff` | Phase 2 | Direct port. |
| `api.debuff.builder.DebuffBuilderFactory` | Phase 2 | Direct port. |
| `api.debuff.builder.IDebuffBuilder` | Phase 2 | Replace `SoundEvent` parameter with `String` sound resource name. |
| `api.enums.EnumDebuffSlot` | Phase 2 | Direct port. |
| `api.enums.EnumHealingType` | Phase 2 | Direct port. |
| `api.enums.EnumPlayerPart` | Phase 2 | Replace `EntityEquipmentSlot` field with 1.7.10 armor index (`0=boots, 1=leggings, 2=chestplate, 3=helmet`). |

### 2.3 API Implementation & Registries (`ichttt.mods.firstaid.common.apiimpl.*`) (4 files)
| 1.11.2 Class | Target Phase | Status / 1.7.10 Port Notes |
| --- | --- | --- |
| `common.apiimpl.DebuffBuilder` | Phase 2 | Use `String` sound name and 1.7.10 `Potion` IDs. |
| `common.apiimpl.DebuffBuilderFactoryImpl` | Phase 2 | Direct port. |
| `common.apiimpl.FirstAidRegistryImpl` | Phase 2 | Add defensive null checks for `DamageSource` & `source.damageType`; replace `EntityEquipmentSlot` with `int`. |
| `common.apiimpl.RegistryManager` | Phase 2 | Map 1.11.2 `DamageSource` names and `MobEffects` to 1.7.10 `DamageSource` & `Potion` constants; use `"firstaid:debuff.heartbeat"`. |

### 2.4 Damage System, Persistence, Debuffs & Distribution (`ichttt.mods.firstaid.common.damagesystem.*`) (14 files)
| 1.11.2 Class | Target Phase | Status / 1.7.10 Port Notes |
| --- | --- | --- |
| `common.damagesystem.capability.CapProvider` | Phase 3 | **Replace** with `IExtendedEntityProperties` implementation (`PlayerDamageModelProperties`). |
| `common.damagesystem.capability.PlayerDataManager` | Phase 3 | Adapt to retrieve `AbstractPlayerDamageModel` from `IExtendedEntityProperties`, handle `PlayerEvent.Clone` & absorption sync. |
| `common.damagesystem.DamageablePart` | Phase 2 | Direct port; replace `ItemStack.EMPTY` with `null`. |
| `common.damagesystem.PartHealer` | Phase 2 | Direct port; replace `ItemStack.EMPTY` with `null`. |
| `common.damagesystem.PlayerDamageModel` | Phase 2 | Remove `PlayerRevive` checks; adapt `EntityPlayer` 1.7.10 methods (`worldObj`, `setHealth`, `getAbsorptionAmount`). |
| `common.damagesystem.debuff.AbstractDebuff` | Phase 2 | Use 1.7.10 `Potion` / `PotionEffect` (`potion.id`). |
| `common.damagesystem.debuff.ConstantDebuff` | Phase 2 | Use 1.7.10 `PotionEffect` constructor `(id, duration, amplifier, ambient)`. |
| `common.damagesystem.debuff.OnHitDebuff` | Phase 2 | Replace `SoundEvent` with `String` sound name; send `MessagePlayHurtSound` with sound string/ID. |
| `common.damagesystem.debuff.SharedDebuff` | Phase 2 | Direct port. |
| `common.damagesystem.distribution.DamageDistribution` | Phase 3 | Replace `EntityEquipmentSlot` with armor index `0..3`; use `player.getCurrentArmor(slot)` and `null` checks. |
| `common.damagesystem.distribution.HealthDistribution` | Phase 3 | Direct port. |
| `common.damagesystem.distribution.PreferredDamageDistribution` | Phase 3 | Replace `EntityEquipmentSlot` with armor index `0..3`. |
| `common.damagesystem.distribution.RandomDamageDistribution` | Phase 3 | Replace `EntityEquipmentSlot` with armor index `0..3`. |
| `common.damagesystem.distribution.StandardDamageDistribution` | Phase 3 | Replace `EntityEquipmentSlot` with armor index `0..3`. |

### 2.5 Items (`ichttt.mods.firstaid.common.items.*`) (3 files)
| 1.11.2 Class | Target Phase | Status / 1.7.10 Port Notes |
| --- | --- | --- |
| `common.items.FirstAidItems` | Phase 4 | Register via `GameRegistry.registerItem` in `preInit`; set `setTextureName("firstaid:...")`. |
| `common.items.ItemHealing` | Phase 4 | Replace `EnumHand`/`ActionResult` with 1.7.10 `onItemRightClick(ItemStack, World, EntityPlayer)`, `addInformation(ItemStack, EntityPlayer, List, boolean)`, `null` checks. |
| `common.items.ItemMorphine` | Phase 4 | Replace `EnumHand`/`ActionResult`/`onItemUseFinish` with 1.7.10 `onEaten`, `onItemRightClick`, `getMaxItemUseDuration`, `EnumAction.drink`. |

### 2.6 Networking (`ichttt.mods.firstaid.common.network.*`) (8 files)
All use `cpw.mods.fml.common.network.simpleimpl.IMessage` / `IMessageHandler` via `SimpleNetworkWrapper`.
Note: 1.7.10 Netty handlers run on the network thread, or on client/server thread depending on Forge version — ensure thread-safe handling and **never** reference `Minecraft.getMinecraft()` in common handler classes (delegate client packet handling through `CommonProxy` / `ClientProxy`).

| 1.11.2 Class | Target Phase | Status / 1.7.10 Port Notes |
| --- | --- | --- |
| `common.network.MessageAddHealth` | Phase 4 | Delegate client execution via `FirstAid.proxy`. |
| `common.network.MessageApplyAbsorption` | Phase 4 | Delegate client execution via `FirstAid.proxy`. |
| `common.network.MessageApplyHealingItem` | Phase 4 | Remove `EnumHand`; use `player.getCurrentEquippedItem()` and `null` checks. |
| `common.network.MessageClientUpdate` | Phase 4 | Update server-side player model / tutorial state. |
| `common.network.MessagePlayHurtSound` | Phase 4 | Send sound string or enum ID instead of `SoundEvent` registry ID; play via `ClientProxy`. |
| `common.network.MessageReceiveConfiguration` | Phase 4 | Sync server config fields to client via `ByteBufUtils` / primitives. |
| `common.network.MessageReceiveDamage` | Phase 4 | Delegate client damage update + flash state via `FirstAid.proxy`. |
| `common.network.MessageResync` | Phase 4 | Sync full NBT damage model (`ByteBufUtils.writeTag` / `readTag`). |

### 2.7 Utilities (`ichttt.mods.firstaid.common.util.*`) (4 files)
| 1.11.2 Class | Target Phase | Status / 1.7.10 Port Notes |
| --- | --- | --- |
| `common.util.ArmorUtils` | Phase 3 | Rewrite armor reduction for 1.7.10 (no `toughness` / `CombatRules`); use `int` slot index `0..3`, `null` checks, `EnchantmentHelper.getEnchantmentModifierDamage(new ItemStack[]{stack}, source)`. |
| `common.util.CommonUtils` | Phase 3 | Remove `PlayerRevive` references; adapt `EntityPlayer.capabilities` / `onDeath` / `worldObj`. |
| `common.util.MorpheusHelper` | Phase 6 | Optional soft-compat if `Loader.isModLoaded("Morpheus")` (verify 1.7.10 Morpheus API). |
| `common.util.ProjectileHelper` | Phase 3 | Adapt `AxisAlignedBB` and `Vec3` (`Vec3.createVectorHelper`) to 1.7.10 APIs; return `int` armor slot. |

### 2.8 Client GUI, HUD, Sound & Tutorial (`ichttt.mods.firstaid.client.*`) (11 files)
All classes strictly `@SideOnly(Side.CLIENT)` and referenced only from `ClientProxy`.

| 1.11.2 Class | Target Phase | Status / 1.7.10 Port Notes |
| --- | --- | --- |
| `client.ClientEventHandler` | Phase 5 | Register instance on both `MinecraftForge.EVENT_BUS` (`RenderGameOverlayEvent`, `GuiOpenEvent`) and `FMLCommonHandler.instance().bus()` (`InputEvent.KeyInputEvent`, `ClientTickEvent`, `ClientDisconnectionFromServerEvent`). |
| `client.DebuffTimedSound` | Phase 5 | Extend `MovingSound` / implement `ITickableSound` using `ResourceLocation("firstaid:debuff.heartbeat")`. |
| `client.HUDHandler` | Phase 5 | Replace `GlStateManager` with `GL11`; restore color/blend/lighting cleanly for **Angelica** compatibility. |
| `client.gui.FlashStateManager` | Phase 5 | Direct port. |
| `client.gui.GuiHealthScreen` | Phase 5 | Remove `EnumHand`; replace `GlStateManager` with `GL11`; adapt 1.7.10 `GuiButton` / `GuiScreen` (`drawScreen`, `mouseClicked`, `actionPerformed`). |
| `client.gui.GuiHoldButton` | Phase 5 | Adapt `GuiButton` (`func_146115_a` / `field_146123_n` hover check — check if AT or subclass override is cleaner in 1.7.10). |
| `client.tutorial.GuiTutorial` | Phase 5 | Replace `GlStateManager` with `GL11`; adapt `GuiScreen` 1.7.10 API. |
| `client.tutorial.TextWrapper` | Phase 5 | Direct port (Java 8). |
| `client.tutorial.TutorialAction` | Phase 5 | Direct port. |
| `client.util.EventCalendar` | Phase 5 | Direct port. |
| `client.util.HealthRenderUtils` | Phase 5 | Replace `GlStateManager` with `GL11`; restore GL state cleanly for **Angelica**; adapt `Gui.drawTexturedModalRect`. |

### 2.9 Excluded Third-Party Stubs (5 files)
| 1.11.2 Class | Disposition | Reason |
| --- | --- | --- |
| `com.creativemd.playerrevive.api.*` (5 files) | **Skip / Do Not Port** | Bundled 1.11.2+ PlayerRevive API stubs; PlayerRevive does not exist on 1.7.10. |

---

## 3. Resource Inventory (`ref/FirstAid-1.11.2/src/main/resources`)

| Resource | Action | 1.7.10 Destination / Notes |
| --- | --- | --- |
| `assets/firstaid/textures/gui/show_wounds.png` | Copied (Phase 1) | `src/main/resources/assets/firstaid/textures/gui/show_wounds.png` |
| `assets/firstaid/textures/items/{bandage,morphine,plaster}.png` | Copied (Phase 1) | `src/main/resources/assets/firstaid/textures/items/*.png` |
| `assets/firstaid/sounds/heartbeat.ogg` | Copied (Phase 1) | `src/main/resources/assets/firstaid/sounds/heartbeat.ogg` |
| `assets/firstaid/sounds.json` | Adapted (Phase 1) | Added `"category": "player"` for 1.7.10 `SoundHandler` |
| `assets/firstaid/lang/{en_us,de_de,zh_cn}.lang` | Copied & Renamed (Phase 1) | Renamed to `en_US.lang`, `de_DE.lang`, `zh_CN.lang` (1.7.10 convention) |
| `assets/firstaid/models/item/*.json` | Skipped | Unused in 1.7.10 (`Item.setTextureName` is used instead) |
| `assets/firstaid/recipes/*.json` | Skipped | Unused in 1.7.10 (`GameRegistry.addRecipe` is used instead) |
| `META-INF/firstaid_at.cfg` | Deferred | Evaluate in Phase 5 only if `GuiIngame.updateCounter` or `GuiButton` access requires a 1.7.10 AT |

---

## 4. Phased Execution Roadmap

1. **Phase 1 — Project Scaffolding & Port Plan (Current):** Configure `gradle.properties`, `mcmod.info`, base `FirstAid` / `CommonProxy` / `ClientProxy` / `Config`, create `PORT_PLAN.md`, migrate 1.7.10 assets, verify clean `./gradlew build`.
2. **Phase 2 — Config, API & Core Damage Model:** Port full `Config` (`Configuration`), `api.*`, `common.apiimpl.*`, `DamageablePart`, `PartHealer`, `PlayerDamageModel`, and debuffs.
3. **Phase 3 — Persistence (`IExtendedEntityProperties`), Armor & Damage Distribution:** Implement `IExtendedEntityProperties` + `PlayerEvent.Clone`, `PlayerDataManager`, `ArmorUtils`, `ProjectileHelper`, `CommonUtils`, damage/health distributions, and core `EventHandler`.
4. **Phase 4 — Items, Recipes, Loot, Commands & Networking:** Port `FirstAidItems`, `ItemHealing`, `ItemMorphine`, crafting recipes, `ChestGenHooks` loot, `DebugDamageCommand`, and all 8 `SimpleNetworkWrapper` packets (with server-safe proxy delegation).
5. **Phase 5 — Client GUI, HUD, Tutorial & Audio:** Port `@SideOnly(Side.CLIENT)` classes (`ClientProxy`, `ClientEventHandler`, `HUDHandler`, `HealthRenderUtils`, `GuiHealthScreen`, `GuiHoldButton`, `GuiTutorial`, `DebuffTimedSound`) with Angelica-safe `GL11` state restoration.
6. **Phase 6 — Dedicated Server & Mod Compatibility Verification:** Verify Dedicated Server startup (zero client classloading), EnviroMine/custom `DamageSource` null-safety, Angelica HUD rendering, optional Morpheus support, and end-to-end gameplay tests.
