# Kế hoạch nâng cấp FirstAid 1.7.10 lên tương đương bản 1.12.2 (`master`)

**Mục tiêu:** Nâng cấp bản port `src/main` (hiện tại tương đương FirstAid 1.11.2, v1.0.0, API v7) lên tương đương nhánh `master` 1.12.2 trong `ref1.12.2/` (FirstAid 1.6.22, API v14) — đặc biệt là toàn bộ hệ thống UI/HUD/Tutorial/Config GUI mới và các cải tiến core về phân phối sát thương, giáp/phù phép theo bộ phận, hiệu ứng thuốc, và đồng bộ mạng — phát hành `v1.1.0`.

**Ràng buộc bất biến:**
- Tuân thủ nghiêm `AGENTS.md` và `RULES.md` (Java 8, Dedicated Server safety — 0 import client trong `common/`, reset trạng thái OpenGL cho `Angelica`, null-check `DamageSource` từ `EnviroMine`/mod thứ 3).
- Không chỉnh sửa `ref/` và `ref1.12.2/`.
- **Giữ nguyên toàn bộ các bản vá riêng cho 1.7.10 đã khóa ở v1.0.0** (xem Mục 4).
- Mọi lệnh build/test chạy trong distrobox `mc-dev` tại `/home/meohunter/Documents/firstaid1.7.10`.

---

## 1. Toàn bộ tính năng & mechanic mới của 1.12.2 cần port (Phase 7B)

### 1.1 Public API nâng cấp (`ichttt.mods.firstaid.api`, API v7 → v14)
- **`FirstAidLivingDamageEvent`** *(mới, `api/event/FirstAidLivingDamageEvent.java`)*: Event `@Cancelable` kế thừa `PlayerEvent`, chứa `beforeDamage`, `afterDamage`, `source`, `undistributedDamage`. Phát ra trong `DamageDistribution.handleDamageTaken(...)` sau phân phối sát thương và trước khi kiểm tra chết; nếu bị hủy sẽ khôi phục `beforeCache` bằng `deserializeNBT`.
- **Builder API cho Damage Distribution** *(mới, `api/distribution/*` & `common/apiimpl/distribution/*`)*:
  - `DamageDistributionBuilderFactory` (`newStandardBuilder`, `newRandomBuilder`, `newEqualBuilder`, `newCustomBuilder`).
  - Hỗ trợ `registerStatic(DamageSource...)` và `registerDynamic(Predicate<DamageSource>)` (ví dụ bắt mọi nguồn nổ bằng `DamageSource::isExplosion`).
  - `IDamageDistribution` thêm `default boolean skipGlobalPotionModifiers()`.
  - `FirstAidRegistry.getDamageDistributionForSource(DamageSource)` (trả `null` nếu không khớp), giữ các hàm cũ dạng `@Deprecated` để tương thích test/API.
- **API `ItemHealing` & `HealingItemApiHelper`** *(mới, `api/item/*`, `common/apiimpl/HealingItemApiHelperImpl.java`, `common/items/DefaultItemHealing.java`)*:
  - `registerHealingType` nhận `Function<ItemStack, Integer>` cho `applyTime` (hỗ trợ thời gian hồi theo từng stack/item và đọc động từ config `InternalHealing`).
- **Debuff dạng `Supplier<IDebuff>`**: `FirstAidRegistry.registerDebuff(EnumDebuffSlot, Supplier<IDebuff>)` tạo instance mới cho từng người chơi, loại bỏ nhu cầu `copy()`.
- **Sửa đồ thị láng giềng `EnumPlayerPart`**: Viết lại toàn bộ `getNeighboursUp/Down/Left/Right` (sửa lỗi topo bản 1.11.2) kèm static BFS validator đảm bảo đồ thị đối xứng và kết nối đủ 8 bộ phận.
- **Mở rộng `AbstractPlayerDamageModel`**: Thêm `applyMorphine(EntityPlayer)`, `sleepHeal(EntityPlayer)`, `revivePlayer(EntityPlayer)`, `runScaleLogic(EntityPlayer)`, `scheduleResync()`, `hasNoCritical()`.

### 1.2 Logic máu, Overflow, Phân phối sát thương & Hitbox
- **Trung tâm hóa `DamageDistribution.handleDamageTaken(...)`**:
  1. Lưu `beforeCache = damageModel.serializeNBT()`.
  2. Áp dụng `ArmorUtils.applyGlobalPotionModifiers` (trừ khi `skipGlobalPotionModifiers()`).
  3. Cộng exhaustion & ghi `CombatTracker`.
  4. Chạy `distributeDamage`, sau đó **phân phối lại 2 tầng** nếu `left > 0 && redistributeIfLeft`: thử `RandomDamageDistribution.getDefault()` (hoặc `NEAREST_KILL` nếu đã thử `NOKILL`), rồi chốt bằng `NEAREST_KILL`.
  5. Phát `FirstAidLivingDamageEvent`; nếu bị hủy thì rollback.
  6. Nếu `damageModel.isDead(player)` gọi `CommonUtils.killPlayer(...)`.
- **Sửa lỗi Overflow giảm sát thương hai lần trong `DamageDistribution.distributeDamage`**:
  - Bỏ qua các slot giáp mà mọi bộ phận đã ở mức `<= minHealth` (không trừ độ bền giáp và không ăn sát thương thừa của bộ phận đã hết máu).
  - Áp dụng công thức unscale khi tràn sát thương sang lớp tiếp theo:
    ```java
    float absorbFactor = originalDamage / dmgAfterReduce;
    float damageDistributed = dmgAfterReduce - damage;
    damage = originalDamage - (damageDistributed * absorbFactor);
    ```
  - Gửi **`MessageUpdatePart`** (trạng thái chính xác `id, maxHealth, absorption, currentHealth`) thay vì gói delta cũ.
- **`StandardDamageDistribution` nâng cấp**:
  - Hỗ trợ `shuffle` (`ignoreOrder`) và `doNeighbours` (`disableNeighbourRestDistribution`).
  - Tràn sát thương đệ quy theo hàng xóm (`getNeighbours()` + `EnumSet<EnumPlayerPart> blockedParts`) thay thế hoàn toàn `PreferredDamageDistribution`.
- **`EqualDamageDistribution`** *(mới)*:
  - Dùng cho mọi nguồn nổ (`DamageSource::isExplosion`, `reductionMultiplier = 0.8F`).
  - Giảm sát thương qua toàn bộ 4 mảnh giáp + potion/enchantment (reflection `applyPotionDamageCalculations`), nhân hệ số `reductionMultiplier`, sau đó chia đều sát thương lên các bộ phận còn máu và đồng bộ qua `MessageSyncDamageModel`. *(Lưu ý: sửa lỗi nhỏ ở dòng 118 bản 1.12.2 bằng cách truyền `damageLeft` thay vì `damage` gốc khi lặp lại vòng lethal).*
- **`DirectDamageDistribution`** *(mới)*: Gây sát thương trực tiếp 1 bộ phận bỏ qua giáp/enchantment (dùng bởi `DebugDamageCommand`).
- **Đăng ký nguồn sát thương mặc định mới (`RegistryManager`)**:
  - Thêm `lightningBolt` → `HEAD` + `CHEST(LEFT_ARM, RIGHT_ARM)` (`ignoreOrder`).
  - Thêm dynamic `isExplosion()` → `EqualDamageDistribution(false, 0.8F)`.
  - Chế độ `hardMode`: khi `true`, `starve` đánh riêng `BODY` (không tràn hàng xóm) và `drown` đánh `BODY` + `HEAD` (`ignoreOrder`, không tràn hàng xóm); khi `false`, `drown`/`inWall`/`suffocate` dùng `ANY_NOKILL` (xem mục 6 về câu hỏi `starve` khi `hardMode = false`).
- **Hitbox & Định vị sát thương mới (`PlayerSizeHelper`, `AABBAlignedBoundingBox`)**:
  - Vùng đứng (`FEET 0..0.15`, `LEGS 0.15..0.45`, `CHEST 0.45..0.80`, `HEAD 0.80..1.00`) và vùng ngồi (`FEET 0..0.15`, `LEGS 0.15..0.40`, `CHEST 0.40..0.75`, `HEAD 0.75..1.00`).
  - Ray-trace đường bay projectile theo 4 bước phình hộp `{0.01F, 0.1F, 0.2F, 0.3F}` thay thế `ProjectileHelper` cũ (nhưng vẫn ưu tiên explicit registry binding trước như Bug #11).
  - **Định vị cận chiến của Mob (`getMeleeDistribution`)**: Kiểm tra mob cận chiến (`EntityAIAttackOnCollide` trên 1.7.10) giao cắt AABB với vùng nào của người chơi (ví dụ nhện, zombie con, cá bạc đánh trúng chân/bàn chân thay vì đánh lên đầu).
- **4 chế độ tính máu vanilla (`VanillaHealthCalculationMode`)**:
  - `AVERAGE_ALL`, `AVERAGE_CRITICAL`, `MIN_CRITICAL`, `CRITICAL_50_PERCENT_OTHER_50_PERCENT` (tự động về `AVERAGE_ALL` khi `noCritical == true`).
- **Scale máu tối đa 2 giai đoạn (`runScaleLogic`)**: Thêm bước cân chỉnh `correcting` nếu chênh lệch tổng `|expectedNewMaxHealth - newMaxHealth| >= 2F`, gọi lại khi respawn và khi nhận `MessageSyncDamageModel(scaleMaxHealth=true)`.
- **Chế độ `noCritical` (`!causeDeathHead && !causeDeathBody`)**: Chỉ chết khi toàn bộ 8 bộ phận về `0`.
- **Giám sát `setHealth` (`watchSetHealth` + `DataWatcherWrapper`)**: Bọc `Entity.dataWatcher` trên server để bắt các mod gọi trực tiếp `player.setHealth(...)`, quy đổi delta âm thành sát thương và delta dương thành `HealthDistribution.addRandomHealth(...)`.
- **Hồi máu khi ngủ theo phần trăm (`sleepHealPercentage = 0.07D`) + cooldown `sleepBlockTicks = 20`**: Chuyển trigger sang `TickEvent.WorldTickEvent` (START) + hỗ trợ tùy chọn mod `Morpheus` qua reflection (`MorpheusHelper`).

### 1.3 Giáp, Phù phép & Kháng sát thương (`ArmorUtils`)
- **Hệ số giáp theo vị trí cấu hình được (`LocationalArmor`)**: `head (6x + 1)`, `chest (2.5x + 0)`, `legs (3x + 0)`, `feet (6x + 0)`. Trên 1.7.10 giữ công thức tuyến tính vanilla `(25 - min(20, totalArmor)) / 25` vì 1.7.10 không có `ARMOR_TOUGHNESS` và `CombatRules`.
- **Hệ thống phù phép (`EnchantmentHandling`)**:
  - Chọn `LOCAL_ENCHANTMENTS` (mặc định) hoặc `GLOBAL_ENCHANTMENTS`.
  - Nhân hệ số `enchantmentMultiplier` (mặc định `4`) cho mảnh giáp bị đánh trúng, kèm bảng `overrideEntries` (mặc định `feather_falling` → `1` để không bị quá mạnh 4×).
- **Cấu hình Resistance (`resistanceReductionPercentPerLevel = 20`, 1..40)**: Áp dụng trong `applyGlobalPotionModifiers`.

### 1.4 Hệ thống Potion & Debuff mới (`common/potion/*`, `common/damagesystem/debuff/*`)
- **Morphine chuyển sang `Potion` thực thụ (`FirstAidPotion`)**:
  - Hiệu ứng không thể giải bằng sữa (`PotionEffect.setCurativeItems(Collections.emptyList())`).
  - Tự động dò slot trống trong `Potion.potionTypes[24..127]` (kèm tùy chọn config `morphinePotionId`, mặc định `-1` auto; mở rộng mảng nếu cần và fallback an toàn sang bộ đếm cũ nếu hết slot).
  - Di cư ngược NBT cũ: `deserializeNBT` đọc key `morphineTicks` cũ nếu có và áp dụng thành `PotionEffect` ở tick kế tiếp.
  - **An toàn Dedicated Server**: `CommonProxy.createMorphinePotion` tạo `FirstAidPotion` (không import client), còn `ClientProxy.createMorphinePotion` tạo `ClientFirstAidPotion extends FirstAidPotion` (nằm trong package `client/`) để vẽ icon Morphine trong `renderInventoryEffect`.
- **Vá thuốc độc vanilla (`PotionPoisonPatched`)**:
  - Thay `Potion.potionTypes[Potion.poison.id]` (ID 19), ủy quyền cho poison gốc với non-player/fake player hoặc `!causeDeathHead && !causeDeathBody`, còn với người chơi sẽ đánh thẳng `RandomDamageDistribution.ANY_NOKILL` (không giết người chơi và vẫn rút máu các chi khi 1 bộ phận chí mạng còn 1 HP), đánh thức nếu đang ngủ và phát tiếng đau.
- **`ConstantDebuff`**: Cập nhật chu kỳ làm mới 79 tick / thời lượng 169 tick (từ 200 / 240).

### 1.5 Config, Command & Packet mới
- **Config mới (`FirstAidConfig`, Forge `Configuration`)**:
  - General: `watchSetHealth = true`, `hardMode = false`, `vanillaHealthCalculation = AVERAGE_ALL`, `useFriendlyRandomDistribution = false`, `debug = false`, `morphinePotionId = -1` *(riêng 1.7.10)*.
  - `InternalHealing`: `bandage` (`totalHeals=4`, `secondsPerHeal=18`, `applyTime=2500`), `plaster` (`totalHeals=2`, `secondsPerHeal=22`, `applyTime=3000`).
  - `ExternalHealing`: đổi `sleepHealing` → `sleepHealPercentage = 0.07D`, thêm `resistanceReductionPercentPerLevel = 20`.
  - `LocationalArmor`: multiplier & offset cho 4 vị trí giáp (không thêm toughness vì 1.7.10 không có thuộc tính này).
  - `EnchantmentHandling`: `armorEnchantmentMode`, `enchantmentMultiplier`, `overrideEntries`.
  - `Overlay`: `vanillaHealthBarMode`, `overlayMode`, `pos`, `displayMode` (`visibleDurationTicks`, `flash`), `alpha`, `xOffset`, `yOffset`, `armorTooltipMode`, `enableEasterEggs`.
  - Giữ lại `debuffs.enableDebuffs` (tương thích config/test 1.7.10) và `enableLowHealthHeartbeat` (mặc định `false`).
- **`DebugDamageCommand`**: Hỗ trợ tham số `ALL` (đánh/hồi cả 8 bộ phận) và **giá trị âm để hồi máu**, đi qua `DirectDamageDistribution` và gửi `MessageSyncDamageModel`.
- **Hệ thống Packet (`SimpleNetworkWrapper`, 100% ủy quyền `FirstAid.proxy`)**:
  - `MessageUpdatePart` *(thay `MessageReceiveDamage`)*: gửi `(byte id, int maxHealth, float absorption, float currentHealth)`.
  - `MessageSyncDamageModel` *(thay `MessageResync`)*: gửi `(NBTTagCompound, boolean scaleMaxHealth)`.
  - `MessageConfiguration` *(thay `MessageReceiveConfiguration`)*: đồng bộ đầy đủ các nhóm config server (`damageSystem`, `externalHealing`, `internalHealing`, `locationalArmor`, `enchantmentHandling`, `scaleMaxHealth`, `capMaxHealth`, `vanillaHealthCalculation`, `useFriendlyRandomDistribution`, `hardMode`, `watchSetHealth`) + backup/restore khi rời server. Đồng thời gửi gợi ý tutorial lên chat nếu `!hasTutorial` và đặt `HUDHandler.ticker = 200`.
  - `MessageClientRequest` *(thay `MessageClientUpdate`)*: `TUTORIAL_COMPLETE`, `REQUEST_REFRESH`.
  - Giữ `MessageApplyHealingItem` (1.7.10 không có offhand nên bỏ `EnumHand`, giữ bản vá clone stack & resync), `MessageAddHealth`, `MessageApplyAbsorption`, `MessagePlayHurtSound` (dùng tên âm thanh `String` chuẩn 1.7.10).

---

## 2. Toàn bộ thay đổi UI / HUD / GUI & Assets mới (Phase 7B & 7C)

### 2.1 HUD Overlay mới (`HUDHandler`, `PlayerModelRenderer`, `FlashStateManager`, `HealthRenderUtils`)
- **`OverlayMode` (7 chế độ, mặc định `PLAYER_MODEL`)**:
  - `OFF`, `NUMBERS`, `HEARTS`, `PLAYER_MODEL`, `PLAYER_MODEL_4_COLORS`, `PLAYER_MODEL_OLD_COLORS`, `PLAYER_MODEL_OLD_4_COLORS`.
- **`PlayerModelRenderer`** *(mới)*:
  - Vẽ hình bóng cơ thể 32×64 GUI pixel từ `simple_health.png` (bảng màu mới) hoặc `simple_health_old.png` (bảng màu cũ), kích thước ảnh 128×128 dùng tỉ lệ UV 256 của `Gui.drawTexturedModalRect`.
  - 6 mức màu rời rạc (hoặc 4 mức khi bật `4_COLORS`): Đầy (`0`), `>75%` (`1`), `>50%` (`2`), `>25%` (`3`), `>0%` (`4`), Chết (`5`), kèm lớp nháy trắng (`yOffset = 64`) khi vừa mất/hồi máu.
  - Hỗ trợ `alpha` (0..200), hiệu ứng ẩn dần (`FADE_TIME = 30` tick) và easter egg xoay vào ngày đặc biệt (bật/tắt qua `enableEasterEggs`).
- **Auto-hide `ticker` & Fade-out**:
  - `visibleDurationTicks` (`-1` luôn hiện, `0..600` tự ẩn sau khi hết thời gian, kèm 30 tick fade-out).
  - `HealthRenderUtils.healthChanged(...)` luôn chạy cho từng bộ phận trước khi bỏ qua render, đảm bảo `FlashStateManager` và `ticker` luôn cập nhật chuẩn.
  - Tính `maxLength` theo pixel thật (`fontRenderer.getStringWidth`) thay vì số ký tự; cập nhật `getMaxRenderSize()` cho chế độ `NUMBERS` và `HEARTS`.
  - Ẩn HUD khi mở chat ở `BOTTOM_LEFT` hoặc mở F3 ở `TOP_LEFT`; khi mở `GuiHealthScreen` vẫn giữ HUD nếu đang dùng chế độ `PLAYER_MODEL`.
- **`FlashStateManager`**: Nâng cấp sang công thức delta thời gian không trạng thái `((worldTime - startTime) / 150) + 1` + `isPaused()`.
- **`HealthRenderUtils`**: Tách công khai `healthChanged(...)` và `drawAsString(...)` (ngưỡng mặc định 8 tim / 12 tim).

### 2.2 Thanh máu Vanilla tùy biến (`FirstaidIngameGui`)
- Hỗ trợ 3 chế độ `VanillaHealthbarMode`: `HIDE` (mặc định), `NORMAL`, `HIGHLIGHT_CRITICAL_PATH`.
- Ở chế độ `HIGHLIGHT_CRITICAL_PATH` (khi `vanillaHealthCalculation == AVERAGE_ALL`): hủy vẽ thanh máu vanilla trong `RenderGameOverlayEvent.Pre(HEALTH)` và tự vẽ lại toàn bộ thanh tim (gồm tim hồi phục nảy, rung khi máu thấp, viền độc/wither, tim vàng absorption), làm nổi bật số nửa tim tương ứng bộ phận chí mạng thấp nhất bằng texture tim Hardcore (`v = 45`), hỗ trợ tách nửa trái/phải tim khi lẻ, cập nhật `GuiIngameForge.left_height` và phát lại `RenderGameOverlayEvent.Post(HEALTH)`.

### 2.3 Màn hình phím `H` (`GuiHealthScreen` & `GuiHoldButton`)
- Nút thoát (`id=9`) đổi nhãn động giữa `gui.done` (khi chỉ xem) và `gui.cancel` (khi đang cầm đồ hồi máu).
- Tooltip bộ phận đang hồi máu hiển thị **2 dòng**: tên vật phẩm (`gui.active_item`) + số giây tới lần hồi kế tiếp (`gui.next_heal`).
- Biểu tượng giường ngủ góc dưới trái dùng `sleepHealPercentage * 100` (`%` máu tối đa) và `bedScaleFactor = 1.5F` vào ngày lễ.
- Nút `resync` góc dưới phải khi bật F3 gửi `MessageClientRequest(REQUEST_REFRESH)`.
- Hỗ trợ `drawAsString` căn lề phải, `FirstAid.isSynced`, phím đóng nhanh bằng chính phím `showWounds`, và getter `getButtons()` phục vụ `GuiTutorial`.

### 2.4 Hướng dẫn tương tác (`GuiTutorial`, `TextWrapper`, `TutorialAction`) *(mới)*
- Khi người chơi chưa hoàn thành tutorial (`!damageModel.hasTutorial`), lúc vào game sẽ nhận thông báo chat `[First Aid] ...` và nhấn phím `H` lần đầu sẽ mở `GuiTutorial`.
- `GuiTutorial` bọc `GuiHealthScreen` chạy trên `demoModel` giả lập, vẽ banner hướng dẫn ở trên (`show_wounds.png`, `v = 139..166`), dòng chữ `"TUTORIAL - NO REAL VALUES"`, nút `">"` đi qua kịch bản tương tác (gây sát thương chân trái → dùng Morphine → hồi máu chân trái → gợi ý giường ngủ → gây sát thương nặng lên đầu → hoàn tất), gửi `TUTORIAL_COMPLETE` và chuyển sang `GuiHealthScreen` thật.

### 2.5 Màn hình Config trong game (`GuiFactory`, `GuiConfigScreen`, `CustomCategoryEntry`) *(mới)*
- Gắn `guiFactory = "ichttt.mods.firstaid.client.config.GuiFactory"` vào `@Mod`.
- Xây dựng danh sách `IConfigElement` trực tiếp từ các category của Forge 1.7.10 `Configuration`.
- Nút `"Show more"` / `"Show less"` lọc ẩn/hiện các tùy chọn nâng cao (tương đương `@ExtraConfig.Advanced` của 1.12.2), giữ trạng thái khi đi vào category con nhờ `CustomCategoryEntry`.

### 2.6 Tiện ích Client bổ sung (`ClientEventHandler`, `EventCalendar`, `ClientProxy`)
- **Tooltip giáp định vị (`ItemTooltipEvent`)**: Với `ItemArmor` / `ISpecialArmor`, hiển thị `+X Locational Armor` (theo `armorTooltipMode`: `REPLACE`, `APPEND`, `NONE`).
- **Tooltip thuốc Resistance**: Tự điều chỉnh phần trăm hiển thị nếu `resistanceReductionPercentPerLevel != 20`.
- **Tooltip đồ hồi máu**: Truyền số tim (`maxHeal / 2`) khớp bản dịch mới `firstaid.tooltip.healer`.
- **F3+B Debug Hitboxes (`RenderLivingEvent.Post`)**: Vẽ khung màu 4 vùng hitbox `HEAD`/`CHEST`/`LEGS`/`FEET` quanh người chơi khi bật debug bounding box.
- **`EventCalendar`**: Tôn trọng cờ `FirstAidConfig.overlay.enableEasterEggs`.

### 2.7 Assets (`src/main/resources/assets/firstaid/`)
- **Textures mới / cập nhật**:
  - Thêm `textures/gui/simple_health.png` (128×128) và `textures/gui/simple_health_old.png` (128×128).
  - Thêm `assets/firstaid/logo.png` (400×400) và cập nhật `logoFile` trong `mcmod.info`.
  - Cập nhật `textures/items/bandage.png` và `textures/items/morphine.png` theo bản 1.12.2 (`show_wounds.png` và `plaster.png` đã giống hệt 100% pixel).
- **Sounds**: Giữ nguyên `heartbeat.ogg` (giống hệt byte-for-byte) và giữ `"category": "player"` trong `sounds.json` (chuẩn bắt buộc của 1.7.10).
- **Lang (chuẩn tên file `ll_CC.lang` của 1.7.10)**:
  - Cập nhật `en_US.lang` (+32 key mới từ 1.12.2 + các key config còn thiếu như `overlaymode`, `displaymode`, `vanillahealthbarmode`, `hardmode`, `debug`, `sethealth`, `resistancereductionpercentperlevel`; cập nhật `firstaid.tooltip.healer` và `gui.sleep_heal_amount`).
  - Cập nhật `de_DE.lang`, bổ sung key mới cho `zh_CN.lang` (không xóa các key đã có của 1.7.10), và thêm `fr_FR.lang`, `ru_RU.lang` từ `ref1.12.2/`.

---

## 3. Bảng quy đổi API 1.12.2 → 1.7.10

| Thành phần / API 1.12.2 | Quy đổi sang 1.7.10 | Ghi chú kỹ thuật & Rủi ro |
|---|---|---|
| `Capabilities` (`ICapabilityProvider`) | `IExtendedEntityProperties` (`PlayerDamageModelProperties` + `PlayerDataManager`) | Giữ kiến trúc EEP hiện tại + `PlayerEvent.Clone` bảo toàn `hasTutorial` và dữ liệu qua chiều không gian. |
| `EntityDataManager` / `DataManagerWrapper` | `DataWatcherWrapper extends DataWatcher` (bọc `Entity.dataWatcher` qua reflection) | 1.7.10 dùng ID `6` cho Health; **Absorption ở 1.7.10 nằm ở field `EntityPlayer.field_110151_bq` chứ không qua DataWatcher**, nên vẫn giữ `syncAbsorption()` polling cho absorption. Không cần Access Transformer. |
| `RegistryEvent.Register<Potion>` / `Potion.getCurativeItems()` | `Potion.potionTypes[]` (ID 24..127) + `PotionEffect.setCurativeItems(emptyList())` | Morphine tách `ClientFirstAidPotion` vào `client/` để 0 client import trong `common/`. `PotionPoisonPatched` ghi đè `Potion.potionTypes[19]` với fallback về poison gốc. |
| `EntityEquipmentSlot` | `int` armor slot (`0=boots, 1=legs, 2=chest, 3=helmet`) | Chú ý `ItemArmor.armorType` trên 1.7.10 bị **đảo ngược** (`0=helmet..3=boots`) — phải chuyển đổi `3 - armor.armorType` khi tính tooltip! |
| `SharedMonsterAttributes.ARMOR` / `ARMOR_TOUGHNESS` / `CombatRules` | `ItemArmor.damageReduceAmount` + công thức tuyến tính 1.7.10 `(25 - min(20, armor)) / 25` | 1.7.10 không có Armor Toughness; `Enchantment` dùng `Enchantment.enchantmentsList` + ánh xạ tên thân thiện (`"minecraft:feather_falling"` → `Enchantment.featherFalling.effectId`). |
| `ForgeHooks.onLivingDamage` | Bỏ qua (1.7.10 chỉ có `LivingHurtEvent`) | Đã nằm trong `LivingHurtEvent(LOWEST)`. |
| `ProjectileImpactEvent` / `Vec3d` / `RayTraceResult` / `AxisAlignedBB.grow` | Gọi trực tiếp `PlayerSizeHelper` trong `LivingHurtEvent` từ `source.getSourceOfDamage()`; dùng `Vec3`, `MovingObjectPosition`, `AxisAlignedBB.expand` | **Lưu ý 1.7.10:** Dùng `entity.boundingBox.minY` thay vì `posY` để tránh lệch eye-height `1.62F` giữa client và server. |
| `EntityAIAttackMelee` | `EntityAIAttackOnCollide` + `mob.tasks.executingTaskEntries` | Kiểm tra null-safe `tasks` và `boundingBox` cho mob từ mod thứ 3. |
| `Totem of Undying` / `PlayerRevive` | Không tồn tại trên 1.7.10 → bỏ qua | Giữ API `revivePlayer()` trong model để mod/command có thể gọi. |
| `Morpheus` (`INewDayHandler`) | Reflection/optional integration khi `Loader.isModLoaded("Morpheus")` | Không thêm dependency biên dịch bắt buộc. |
| `@Config` / `ExtraConfig` | Forge `Configuration` + `MessageConfiguration` đồng bộ tường minh (gồm cả `enum`) | Sửa luôn lỗi 1.12.2 vốn bỏ sót đồng bộ các trường `enum`! |
| `GlStateManager` | `GL11.*` + `OpenGlHelper.glBlendFunc` | **Bắt buộc cho Angelica:** Mọi hàm render (`HUDHandler`, `PlayerModelRenderer`, `FirstaidIngameGui`, `GuiHealthScreen`, `GuiTutorial`, `GuiHoldButton`, `ClientEventHandler` F3+B, `ClientFirstAidPotion`) phải dùng `try/finally` lưu & khôi phục `GL_BLEND`, `GL_LIGHTING`, `GL_ALPHA_TEST`, `GL_TEXTURE_2D`, `glDepthMask`, matrix, texture `Gui.icons` và **`GL11.glColor4f(1F, 1F, 1F, 1F)`**. |
| `GuiScreen` / `GuiButton` / `GuiIngame` | `mouseMovedOrUp`, `xPosition/yPosition`, `fontRendererObj`, `Gui.icons`, `GuiInventory.func_147046_a`, `GuiScreen.itemRender`, `mc.thePlayer/theWorld/mcProfiler` | `FirstaidIngameGui` tự lưu state (`rand`, `playerHealth`, `lastSystemTime`, `healthUpdateCounter`) thay vì dùng AT vào `GuiIngame`. |
| `IModGuiFactory` / `GuiConfig` | `cpw.mods.fml.client.IModGuiFactory` + `cpw.mods.fml.client.config.GuiConfig` | Khởi tạo từ `List<IConfigElement>` lấy từ `Configuration.getCategory(...)`. |
| `KeyConflictContext` / `ISelectiveResourceReloadListener` | `KeyBinding` 1.7.10 (guard `mc.currentScreen == null`) + `IResourceManagerReloadListener` | Đăng ký `ClientEventHandler.INSTANCE` trên cả `MinecraftForge.EVENT_BUS` và `FMLCommonHandler.instance().bus()`. |
| `fastutil` (`Object2IntOpenHashMap`, `Int2IntArrayMap`) | `EnumMap<EnumPlayerPart, Integer>` + `int[]` | Không có thư viện `fastutil` trên 1.7.10. |

---

## 4. Các bản vá 1.7.10 v1.0.0 bắt buộc GIỮ NGUYÊN

1. **Công thức chế tạo `Items.string`** (`FirstAidItems.registerRecipes()`): Dùng trực tiếp `Items.string` và `Blocks.wool` (`WILDCARD_VALUE`) — không đổi sang oreDict `"string"` vốn không tồn tại trong vanilla 1.7.10.
2. **Clone `ItemStack` cho `PartHealer` khi dùng miếng cuối** (`PartHealer.copySingleStack`, `MessageApplyHealingItem`): Luôn sao chép stack với `stackSize = 1`, không trừ item khi Creative, đặt slot về `null` khi `stackSize <= 0`, gọi `markDirty()`.
3. **Mapping `EnviroMine` & mod 1.7.10** (`RegistryManager`): Giữ nguyên `dehydration`, `thirst`, `heatstroke`, `hypothermia`, `frostbite` (`BODY -> HEAD`), `fallingBlock` (`HEAD`), `suffocate` (`ANY_NOKILL`), kèm null-check `DamageSource` và `source.damageType` ở mọi điểm nhận sát thương.
4. **Kiểm tra `nbt.hasKey(..., Constants.NBT.TAG_COMPOUND)` trong `deserializeNBT`** (`PlayerDamageModel`, `DamageablePart`): Không ép kiểu mù `(NBTTagCompound)` từ `getTag()`, giữ clamp máu `[0, maxHealth]` và reset sạch `activeHealer`/`absorption` khi thiếu key.
5. **Guard `Float.NaN` / `Float.isInfinite` / giá trị âm**: Giữ ở `DamageablePart` (`heal`, `damage`, `setAbsorption`), `PlayerDamageModel` (`tick`, `setAbsorption`), `EventHandler.onLivingHurt` (kèm ngưỡng `/kill >= 3.4028235E37F` và guard Creative/Invulnerable), và `DamageDistribution`.
6. **Xóa giáp hỏng về `null` trong `ArmorUtils`**: Khi `stackSize <= 0` sau `damageItem`/`damageArmor`, gán `player.inventory.armorInventory[slot] = null` (và giữ guard null-safe cho `ISpecialArmor.getProperties(...)` cùng giới hạn tỷ lệ hấp thụ < 100%).
7. **An toàn Dedicated Server & `ClientConfigurationHandler`**: 0 import `net.minecraft.client.*` / `org.lwjgl.*` trong `common/`; giữ bộ đệm `ClientConfigurationHandler` chờ `mc.thePlayer != null` khi vào server MP; giữ `ItemMorphine` không tiêu hao trong Creative; giữ `SharedDebuff` dùng `float` thay vì `int`; giữ hoàn tất registry ở `FMLLoadCompleteEvent`.

---

## 5. Kế hoạch thực thi theo Phase & Kiểm thử

### Phase 7B — Port Logic, Config, Packet & Assets mới
1. Cập nhật tài nguyên trong `src/main/resources/assets/firstaid/` (`simple_health.png`, `simple_health_old.png`, `logo.png`, cập nhật `bandage.png`/`morphine.png`, `mcmod.info`, các file `.lang` chuẩn `ll_CC.lang`).
2. Nâng cấp `api/`, `common/apiimpl/`, `common/FirstAidConfig.java`, `common/damagesystem/` (model, part, debuff, distribution), `common/potion/`, `common/util/` (`ArmorUtils`, `CommonUtils`, `PlayerSizeHelper`, `AABBAlignedBoundingBox`, `MorpheusHelper`), `common/DataWatcherWrapper.java`, `common/items/`, `common/DebugDamageCommand.java`, `common/EventHandler.java`, và `common/network/`.
3. Chạy kiểm tra:
   ```bash
   distrobox enter mc-dev -- bash -lc "cd /home/meohunter/Documents/firstaid1.7.10 && ./gradlew build"
   ```

### Phase 7C — Port UI/HUD/Tutorial/Config GUI & Test Suite
1. Port toàn bộ `client/`: `HUDHandler`, `PlayerModelRenderer`, `FirstaidIngameGui`, `FlashStateManager`, `HealthRenderUtils`, `GuiHealthScreen`, `GuiHoldButton`, `GuiTutorial`, `TextWrapper`, `TutorialAction`, `GuiFactory`, `GuiConfigScreen`, `CustomCategoryEntry`, `ClientFirstAidPotion`, `ClientEventHandler`, `EventCalendar`, `ClientProxy`, `ClientConfigurationHandler`.
2. Kiểm tra kỹ trạng thái GL11 cho `Angelica` và Dedicated Server safety (0 client token trong `common/`).
3. Giữ nguyên toàn bộ test hồi quy cũ trong `src/test/java/` (cập nhật lời gọi nếu chữ ký đổi) và bổ sung JUnit test cho tính năng 1.12.2 mới:
   - `FirstAidLivingDamageEvent` (nhận & hủy rollback).
   - `EqualDamageDistribution` (nổ, chia đều, reduction multiplier) & `DirectDamageDistribution` & `StandardDamageDistribution` (tràn láng giềng BFS, `ignoreOrder`, `disableNeighbourRestDistribution`).
   - `EnumPlayerPart` đồ thị láng giềng mới.
   - `LocationalArmor` config, `EnchantmentHandling` (`LOCAL` vs `GLOBAL`, `feather_falling` override), `resistanceReductionPercentPerLevel`.
   - `VanillaHealthCalculationMode` (cả 4 chế độ) + `noCritical` + 2-stage `runScaleLogic`.
   - `PlayerSizeHelper` (projectile ray-trace đứng/ngồi + melee mob AABB).
   - `FirstAidPotion` (Morphine không giải bằng sữa + di cư NBT `morphineTicks` cũ) & `PotionPoisonPatched` (không giết người chơi).
   - `DataWatcherWrapper` (`watchSetHealth` dương/âm) & `sleepHealPercentage` + `sleepBlockTicks`.
   - `DebugDamageCommand` (`ALL` & giá trị âm hồi máu).
   - `MessageUpdatePart`, `MessageSyncDamageModel`, `MessageConfiguration`, `MessageClientRequest` round-trip.
   - Asset tests bổ sung (`simple_health.png`, `simple_health_old.png`, `logo.png`, `fr_FR.lang`, `ru_RU.lang`, key lang 1.12.2).
4. Chạy build phát hành:
   ```bash
   distrobox enter mc-dev -- bash -lc "cd /home/meohunter/Documents/firstaid1.7.10 && VERSION=1.1.0 ./gradlew clean test build"
   ```
   Xác nhận toàn bộ test pass và kiểm tra file kết quả `build/libs/firstaid-1.1.0.jar`.

---

## 6. Các điểm cần xác nhận trước khi chạy Phase 7B

1. **Hành vi mặc định của `starve` khi `hardMode = false`**:
   - Ở bản 1.11.2 (v1.0.0 hiện tại, Bug #12 test), `starve` luôn chỉ đánh vào `[BODY]`.
   - Ở bản 1.12.2, khi `hardMode = false` (mặc định), `starve` đổi sang `ANY_NOKILL` (chỉ chuyển về `[BODY]` không tràn khi `hardMode = true`).
   - **Đề xuất:** Theo đúng hành vi 1.12.2 (`hardMode = false` → `ANY_NOKILL`, `hardMode = true` → `[BODY]`), và cập nhật test Bug #12 để kiểm tra cả hai nhánh `hardMode = true/false` (vẫn giữ test `EnviroMine` nguyên vẹn). Hoặc nếu muốn giữ `starve = [BODY]` ở cả hai chế độ, hãy báo lại.
2. **Công thức giáp trên 1.7.10**:
   - Đề xuất dùng hệ số `LocationalArmor` mới của 1.12.2 (`head 6x+1`, `chest 2.5x`, `legs 3x`, `feet 6x`) kết hợp công thức giảm sát thương tuyến tính chuẩn 1.7.10 `(25 - min(20, armor)) / 25` (không thêm Armor Toughness vì vanilla 1.7.10 không có thuộc tính này).
3. **Ngôn ngữ bổ sung**:
   - Ngoài `en_US.lang`, `de_DE.lang`, `zh_CN.lang`, có sẵn `fr_FR.lang` và `ru_RU.lang` trong `ref1.12.2/` — đề xuất port luôn cả 5 file theo chuẩn đặt tên 1.7.10 (`ll_CC.lang`).
