# Phase 9D — Production Dedicated Server Threat-Model & Multiplayer Audit

- **Phạm vi kiểm toán:** Toàn bộ `src/main` và `src/test/java` (chế độ READ-ONLY, không chỉnh sửa mã nguồn).
- **Môi trường mục tiêu:** Dedicated Server Minecraft 1.7.10 (Forge 10.13.4.1614, Java 8, chạy 24/7 ở 20 TPS) cài chung `EnviroMine`, `Lycanites Mobs`, `Glenn's Gases`, `Primal`, `Tinkers' Construct`, `ArchaicFix`, `Hodgepodge`, `NEI`.
- **Thang mức độ:** `[S0 - CRITICAL]` | `[S1 - HIGH]` | `[S2 - MEDIUM]` | `[CLEAR]`

---

## Tóm tắt Điều hành (Executive Summary)

| Mức độ | Số lượng | Hạng mục chính |
| :--- | :---: | :--- |
| **`[S0 - CRITICAL]`** | **2** | (1) Server `IMessageHandler` chạy trực tiếp trên Netty IO thread gây race condition / item dupe / corrupt NBT; (2) `CommonUtils.killPlayer` không gọi `onDeath` khi kích hoạt ngoài `attackEntityFrom` (`DataWatcherWrapper`, `/damagePlayerPart`). |
| **`[S1 - HIGH]`** | **4** | (3) `MessageApplyHealingItem` thiếu check trạng thái chết, `activeHealer != null`, cooldown `applyTime` và bị log spam DoS; (4) `MessageClientRequest(REQUEST_REFRESH)` không có rate-limit gây CPU/GZIP amplification DoS; (5) Toàn bộ 8 packet thiếu kiểm tra `buf.isReadable()`/`readableBytes()` trong `fromBytes`; (6) Memory leak dài hạn ở `PlayerDataManager.tutorialDone` không dọn khi logout. |
| **`[S2 - MEDIUM]`** | **5** | (7) `runScaleLogic` (Tinkers' Heart Canister) thiếu resync & guard `NaN`; (8) `DataWatcherWrapper` full-heal không sync & rủi ro ASM đọc `watchedObjects`; (9) `ItemMorphine.onEaten` trả về `stackSize == 0`; (10) `ArmorUtils` thiếu guard `NaN` từ `ISpecialArmor`; (11) Một số bài test trong `src/test/java` chỉ grep text file nguồn thay vì test hành vi thực thi. |
| **`[CLEAR]`** | **6** | Dedicated Server Client Isolation; SRG/Obfuscation Reflection Safety; `FakePlayer` Safety; `RecipeSorter` & Recipe `Primal`; `DamageSource` null/`NaN`/`0` & Absorption loop; `pendingDeathRespawns` lifecycle. |

---

## 1. Bảo mật Packet & Chống Exploit/Dupe trên Server Public

### `[S0 - CRITICAL]` 1.1. Server-side `IMessageHandler` chạy trực tiếp trên Netty IO Thread (Race Condition, Item Dupe & Corrupt State)
- **Vị trí:**
  - `src/main/java/ichttt/mods/firstaid/common/network/MessageApplyHealingItem.java:41-47, 58-92`
  - `src/main/java/ichttt/mods/firstaid/common/network/MessageClientRequest.java:46-66`
- **Phân tích:**
  Trong Minecraft 1.7.10 Forge (`SimpleNetworkWrapper`), `IMessageHandler.onMessage()` được thực thi **trực tiếp trên luồng `Netty IO #N`**, KHÔNG phải Server Main Tick Thread (khác với 1.8+ có `WorldServer.addScheduledTask`).
  - `MessageApplyHealingItem.Handler.onMessage` gọi thẳng `applyHeldHealingItem(player, message.part)` trên Netty thread: đọc `player.getCurrentEquippedItem()`, thực hiện `stack.stackSize--`, `player.inventory.setInventorySlotContents(...)`, `player.inventory.markDirty()`, gán `damageablePart.activeHealer = healer`, gọi `player.addChatMessage(...)` và gửi `MessageSyncDamageModel`.
  - `MessageClientRequest.Handler.onMessage` trực tiếp sửa `damageModel.hasTutorial = true` và gọi `new MessageSyncDamageModel(damageModel, true)` (gọi `damageModel.serializeNBT()`) trên Netty thread trong khi Server Main Thread đang đồng thời chạy `PlayerDamageModel.tick()` / `DamageablePart.tick()` / `DamageDistribution`.
- **Kịch bản tái hiện:**
  1. **Dupe / Ghost Inventory:** Client độ chế gửi packet `MessageApplyHealingItem` đồng thời với packet ném vật phẩm (`C07PacketPlayerDigging` DROP) hoặc di chuyển slot (`C0EPacketClickWindow` / `C09PacketHeldItemChange`). Do `stack.stackSize--` trên Netty thread không đồng bộ với Server Main Thread đang xử lý inventory, người chơi có thể vừa gắn `activeHealer` vừa ném miếng băng ra đất, hoặc làm sai lệch `stackSize`.
  2. **Corrupt State / Exception:** Client spam `REQUEST_REFRESH` đúng lúc player đang nhận sát thương hoặc `activeHealer` chuyển sang `null` trong `DamageablePart.tick()` -> đọc trạng thái nửa vời khi `serializeNBT()` hoặc NPE khi `activeHealer` bị null giữa lệnh `if (activeHealer != null && activeHealer.stack != null)` (`DamageablePart.java:113-115`).
- **Hướng vá an toàn nhất:**
  - Tạo một `ConcurrentLinkedQueue<Runnable>` cấp server (hoặc per-player queue có giới hạn kích thước) và drain trong `TickEvent.ServerTickEvent` (`Phase.START` hoặc `Phase.END`) trên Main Server Thread.
  - `MessageApplyHealingItem.Handler` và `MessageClientRequest.Handler` chỉ kiểm tra đầu vào cơ bản rồi đẩy `Runnable` vào queue; khi chạy trên Main Thread phải kiểm tra lại `player.isEntityAlive()` và `player.playerNetServerHandler != null` trước khi đọc/trừ item hoặc serialize model.

### `[S1 - HIGH]` 1.2. `MessageApplyHealingItem` thiếu kiểm tra trạng thái sống/chết, `activeHealer != null`, cooldown `applyTime` và có nguy cơ Log Spam DoS
- **Vị trí:** `src/main/java/ichttt/mods/firstaid/common/network/MessageApplyHealingItem.java:51-94`
- **Phân tích:**
  - Đã kiểm tra tốt: `part == null`, `stack == null || stack.getItem() == null || stack.stackSize <= 0`, tra cứu `FirstAidRegistryImpl.INSTANCE.getPartHealer(healerStack)`, và xóa slot khi `stack.stackSize <= 0` (tránh ghost item `stackSize == 0` ở chế độ đơn luồng).
  - **Các lỗ hổng còn tồn tại trên server public:**
    1. **Bỏ qua `applyTime` (Instant Heal Exploit):** Server không kiểm tra thời gian giữ nút (`bandage.applyTime = 2500ms`, `plaster.applyTime = 3000ms`). Client độ chế cầm 1 stack Bandage có thể gửi 8 packet `MessageApplyHealingItem` cho 8 bộ phận trong **1 tick (0ms)** giữa giao tranh PvP/PvE.
    2. **Không kiểm tra `damageablePart.activeHealer != null`:** Client disable nút trong `GuiHealthScreen.java:320`, nhưng server cho phép ghi đè `activeHealer` đang chạy, khiến client lag/hack có thể tiêu tốn oan item hoặc reset tiến trình băng.
    3. **Không kiểm tra `player.isDead || player.getHealth() <= 0F || damageModel.isDead(player)`:** Client độ chế có thể gửi packet khi đã chết.
    4. **Log Spam DoS:** Lines 60-61 và 69-72 ghi `FirstAid.LOG.warn(...)` trên **mỗi** packet gửi sai (tay rỗng / item rác). Kẻ tấn công gửi 500–1000 packet/giây sẽ làm phình file log server rất nhanh và gây nghẽn disk I/O.
- **Kịch bản tái hiện:**
  - Hacked client cầm 8 Bandage, gửi liên tiếp 8 packet `MessageApplyHealingItem(1..8)` trong cùng 1 tick -> cả 8 bộ phận được băng ngay lập tức mà không tốn 20 giây giữ nút.
  - Hacked client để tay không và gửi 1000 packet/giây `MessageApplyHealingItem(HEAD)` -> hàng nghìn dòng `WARN` tràn ổ đĩa server.
- **Hướng vá an toàn nhất:**
  - Từ chối nếu `!player.isEntityAlive() || damageModel.isDead(player)` hoặc `damageablePart.activeHealer != null`.
  - Áp dụng cooldown tối thiểu phía server theo từng player dựa trên `world.getTotalWorldTime()` (ví dụ chặn áp dụng liên tiếp nhanh hơn `Math.max(5, applyTimeMs / 50 - 5)` ticks; lưu timestamp trên `EntityPlayer` / `PlayerDamageModel` để tự hủy khi player thoát).
  - Hạ log invalid packet xuống `LOG.debug` hoặc rate-limit cảnh báo tối đa 1 lần / 10 giây mỗi player.

### `[S1 - HIGH]` 1.3. `MessageClientRequest(REQUEST_REFRESH)` không có Rate-Limit -> CPU / Bandwidth Amplification DoS
- **Vị trí:** `src/main/java/ichttt/mods/firstaid/common/network/MessageClientRequest.java:60-64`
- **Phân tích:**
  Client chỉ cần gửi 1 byte payload (`Type.REQUEST_REFRESH`), server lập tức gọi `damageModel.serializeNBT()` và gửi `MessageSyncDamageModel` — trong đó `ByteBufUtils.writeTag` nén NBT bằng GZIP (`CompressedStreamTools.compress`). Không có cooldown hay rate-limit.
- **Kịch bản tái hiện:**
  Một client độ chế spam `MessageClientRequest(REQUEST_REFRESH)` liên tục vài nghìn lần/giây -> khuếch đại băng thông chiều ra (1 byte vào -> vài trăm byte ra) và đốt CPU vào tác vụ nén GZIP ngay trên Netty IO thread.
- **Hướng vá an toàn nhất:**
  - Chuyển xử lý sang Main Server Thread (xem 1.1) và thêm cooldown tối thiểu 20–40 ticks (1–2 giây) cho mỗi player đối với `REQUEST_REFRESH`.

### `[S1 - HIGH]` 1.4. Thiếu kiểm tra `buf.isReadable()` / `readableBytes()` trong `fromBytes` của tất cả 8 Packet
- **Vị trí:**
  - **C2S (ưu tiên cao — nhận trực tiếp từ client không tin cậy):**
    - `src/main/java/ichttt/mods/firstaid/common/network/MessageApplyHealingItem.java:30-33` (`buf.readByte()` không check `buf.isReadable()`).
    - `src/main/java/ichttt/mods/firstaid/common/network/MessageClientRequest.java:25-28` (`buf.readByte()` không check `buf.isReadable()`).
  - **S2C (phòng vệ bổ sung & kiểm tra `NaN`/`Infinity`):**
    - `src/main/java/ichttt/mods/firstaid/common/network/MessageAddHealth.java:22-27` (đọc 8 float = 32 bytes không check `readableBytes() >= 32`; không lọc `NaN`/`Infinity`; `toBytes` không check `table == null`).
    - `src/main/java/ichttt/mods/firstaid/common/network/MessageApplyAbsorption.java:21-23` (đọc 4 bytes không check `readableBytes() >= 4`; không lọc `NaN`/`Infinity`).
    - `src/main/java/ichttt/mods/firstaid/common/network/MessageUpdatePart.java:35-40` (đọc 13 bytes không check `readableBytes() >= 13`; đã có lọc `NaN`/`Infinity` ở `Handler`).
    - `src/main/java/ichttt/mods/firstaid/common/network/MessagePlayHurtSound.java:24-27` (không check `isReadable()`).
    - `src/main/java/ichttt/mods/firstaid/common/network/MessageSyncDamageModel.java:27-30` (không check `isReadable()`).
    - `src/main/java/ichttt/mods/firstaid/common/network/MessageConfiguration.java:104-116` (`rawOverrideCount` đọc trực tiếp `buf.readInt()` không chặn giá trị âm hoặc quá lớn trước vòng lặp `for (int i = 0; i < rawOverrideCount; i++)`).
- **Kịch bản tái hiện:**
  Client độ chế gửi gói tin custom payload của kênh `firstaid` chỉ chứa byte discriminator của `MessageApplyHealingItem` hoặc `MessageClientRequest` với 0 byte dữ liệu phía sau -> Netty ném `IndexOutOfBoundsException` liên tục trong pipeline server.
- **Hướng vá an toàn nhất:**
  - Tại `MessageApplyHealingItem.fromBytes` và `MessageClientRequest.fromBytes`: kiểm tra `if (!buf.isReadable()) { this.part = null; return; }` (và `this.type = null;`).
  - Tại các packet S2C: kiểm tra `buf.readableBytes() >= expectedBytes` và kiểm tra `Float.isNaN` / `Float.isInfinite` cho `MessageAddHealth` và `MessageApplyAbsorption`.

### `[S2 - MEDIUM]` 1.5. `ItemMorphine.onEaten` trả về `ItemStack` có `stackSize == 0` thay vì `null`
- **Vị trí:** `src/main/java/ichttt/mods/firstaid/common/items/ItemMorphine.java:35-38`
- **Phân tích:**
  Với người chơi thường, vanilla `EntityPlayer.onItemUseFinish()` có đoạn xóa slot khi `itemstack.stackSize == 0` nên không sinh ghost item. Tuy nhiên nếu một mod khác (auto-feeder, bauble, máy tự động) gọi trực tiếp `ItemMorphine.onEaten(stack, world, player)` và sử dụng lại `ItemStack` trả về mà không tự kiểm tra `stackSize == 0`, sẽ tạo ghost item `stackSize == 0` có thể dùng vô hạn.
- **Hướng vá an toàn nhất:**
  - Trả về `return stack.stackSize <= 0 ? null : stack;` (và kiểm tra đầu hàm `if (stack == null || stack.stackSize <= 0) return null;`).

---

## 2. Vòng đời Người chơi & Chống Rò rỉ RAM (2–3 tháng, 20 TPS)

### `[S0 - CRITICAL]` 2.1. `CommonUtils.killPlayer` không kích hoạt `player.onDeath(source)` khi gọi ngoài `EntityLivingBase.attackEntityFrom`
- **Vị trí:**
  - `src/main/java/ichttt/mods/firstaid/common/util/CommonUtils.java:51-61`
  - Gọi gián tiếp từ `DamageDistribution.java:86-88` <- `DataWatcherWrapper.java:107-118` và `DebugDamageCommand.java:88-96`.
- **Phân tích:**
  `CommonUtils.killPlayer` chỉ đặt DataWatcher ID 6 (`health`) về `0.0F` (`wrapper.setHealthDirect(0F)` hoặc `player.setHealth(0F)`).
  - Khi đi từ `EventHandler.onLivingHurt` (bên trong `EntityLivingBase.attackEntityFrom`), sau khi `damageEntity` trả về, `attackEntityFrom` tự kiểm tra `if (this.getHealth() <= 0.0F) this.onDeath(source);` nên hoạt động đúng.
  - **NHƯNG** khi sát thương đi từ `DataWatcherWrapper.updateObject` (một mod khác gọi trực tiếp `player.setHealth(newHealth)`) hoặc từ lệnh `/damagePlayerPart`: không có `attackEntityFrom` ở trên call stack! Do đó `setHealthDirect(0F)` **KHÔNG BAO GIỜ** gọi `player.onDeath(source)`.
- **Kịch bản tái hiện:**
  1. Một mod (ví dụ EnviroMine, Blood Magic, Witchery, hoặc mod boss) trừ máu người chơi bằng `player.setHealth(player.getHealth() - 6F)` khi HEAD/BODY còn thấp (với cấu hình mặc định `watchSetHealth = true`).
  2. `DataWatcherWrapper` chặn lại, chuyển sang `DamageDistribution.handleDamageTaken` -> HEAD/BODY về `0F` -> gọi `CommonUtils.killPlayer` -> `setHealthDirect(0F)`.
  3. Người chơi bị kẹt ở trạng thái 0 HP mà `onDeath()` không chạy (`LivingDeathEvent` không nổ, không có death message, đồ không rơi đúng chu trình, `deathTime` tick tới 20 rồi `setDead()` gây kẹt/lỗi session player trên server).
- **Hướng vá an toàn nhất:**
  - Tách rõ đường gọi: khi `killPlayer` được kích hoạt từ `DataWatcherWrapper` hoặc `DebugDamageCommand` (ngoài `attackEntityFrom`), cần kích hoạt chết hợp lệ (ví dụ truyền cờ `boolean triggerOnDeath` hoặc gọi `player.onDeath(source != null ? source : DamageSource.generic)` khi `!player.isDead` và chưa vào `onDeath`, lưu ý **không** gọi `onDeath` lần 2 trong đường `onLivingHurt` để tránh dupe đồ rơi).

### `[S1 - HIGH]` 2.2. Memory Leak dài hạn: `PlayerDataManager.tutorialDone` phình to vô hạn suốt vòng đời server
- **Vị trí:**
  - `src/main/java/ichttt/mods/firstaid/common/damagesystem/eep/PlayerDataManager.java:20`
  - `src/main/java/ichttt/mods/firstaid/common/EventHandler.java:264`
  - `src/main/java/ichttt/mods/firstaid/common/network/MessageClientRequest.java:59`
  - `src/main/java/ichttt/mods/firstaid/FirstAid.java:105`
- **Phân tích:**
  `PlayerDataManager.tutorialDone` là `static Set<String>` được thêm tên người chơi mỗi khi đăng nhập (nếu `hasTutorial == true`) hoặc khi hoàn thành tutorial, nhưng **chỉ được `clear()` trong `FMLServerStoppedEvent`** và **không bao giờ `remove()` trong `PlayerLoggedOutEvent`**.
  Ngoài ra, `hasTutorial` đã được lưu bền vững trong NBT của `PlayerDamageModelProperties` và được sao chép đầy đủ qua `PlayerEvent.Clone` (cả `wasDeath = true` lẫn `false`). Việc dùng `getCommandSenderName()` thay vì `UUID` cũng có nguy cơ lệch khi đổi tên tài khoản.
- **Kịch bản tái hiện:**
  Server public chạy liên tục 2–3 tháng không restart với hàng chục nghìn tài khoản (hoặc bot spam join/leave) -> `tutorialDone` tích tụ vô hạn trong heap RAM.
- **Hướng vá an toàn nhất:**
  - Gọi `PlayerDataManager.tutorialDone.remove(player.getCommandSenderName())` trong `EventHandler.onPlayerLoggedOut` (hoặc chuyển key sang `UUID` và vẫn remove khi logout).

### `[CLEAR]` 2.3. Các cấu trúc `static` khác & `pendingDeathRespawns` / Vòng đời End-Nether / Absorption
- **Quét toàn bộ `static` collection trong `src/main`:**
  - `EventHandler.pendingDeathRespawns` (`EventHandler.java:51`): `ConcurrentHashMap`-backed `Set`, được xóa đúng ở `onPlayerRespawn` (line 292), `onPlayerLoggedOut` (line 277) và `FMLServerStoppedEvent` (`FirstAid.java:106`). Không leak.
  - `RegistryManager.debuffConfigErrors`, `FirstAidRegistryImpl.*`, `CommonUtils.SLOT_TO_PARTS`, `PlayerSizeHelper.NORMAL_BOXES/SNEAKING_BOXES`, `HealthDistribution.PARTS`: chỉ khởi tạo một lần lúc startup. Không leak.
  - `HealthRenderUtils.*`, `DebuffTimedSound.ACTIVE_SOUNDS`, `GuiConfigScreen.ADVANCED_OPTIONS`: nằm trong `client/` có `@SideOnly(Side.CLIENT)`, không tồn tại trên Dedicated Server.
- **Vòng đời End/Nether & Absorption:**
  - `PlayerEvent.Clone(wasDeath=false)` (qua cổng End) sao chép nguyên NBT gồm máu bị thương, `activeHealer`, `morphineTicks`, `absorption`, `hasTutorial` và xóa khỏi `pendingDeathRespawns` -> `onPlayerRespawn` không hồi đầy máu sai và gửi `MessageSyncDamageModel(damageModel, true)`.
  - `PlayerChangedDimensionEvent` (Nether / Twilight Forest) giữ nguyên `EntityPlayerMP` và gửi `MessageSyncDamageModel(damageModel, true)`.
  - `PlayerDamageModel.syncAbsorption` (`PlayerDamageModel.java:368-396`) xử lý đúng cờ `absorptionLoadedFromNbt` (không xóa absorption khi đăng nhập/đổi chiều) và clamp `player.setAbsorptionAmount(clampedAbsorption)` (không gây vòng lặp hồi đầy absorption hoặc spam packet).
  - Không phát hiện kịch bản death loop khi deserialize NBT rỗng/thiếu key (`DamageablePart.deserializeNBT` giữ nguyên default HP và chặn `NaN`/`Infinity`).

---

## 3. An toàn `FakePlayer`, Mod Quái & Mod Tăng Máu

### `[S2 - MEDIUM]` 3.1. `Tinkers' Construct` (Heart Canister thay đổi `maxHealth` động khi `scaleMaxHealth = true`): Thiếu resync client & không guard `NaN`
- **Vị trí:** `src/main/java/ichttt/mods/firstaid/common/damagesystem/PlayerDamageModel.java:203-205, 304-366`
- **Phân tích:**
  1. Khi `scaleMaxHealth = true` và người chơi đeo/tháo Heart Canister (hoặc attribute modifier đổi `maxHealth` giữa chừng, đặc biệt sau respawn/đổi chiều hoặc khi đang ở Creative mode rồi chuyển sang Survival), `runScaleLogic(player)` thay đổi `part.maxHealth` và clamp `currentHealth` trên server nhưng **không gọi `scheduleResync()`** khi `prevScaleFactor != globalFactor` -> có thể gây lệch hiển thị `maxHealth`/`currentHealth` giữa client và server cho đến lần nhận sát thương/hồi máu kế tiếp.
  2. Nếu một mod lỗi tạo attribute modifier làm `player.getMaxHealth()` trả về `Float.NaN` hoặc `<= 0F`: vì `NaN != NaN` luôn là `true`, `runScaleLogic` chạy lại trên mọi tick, và `tick()` (`PlayerDamageModel.java:181-183`) ghi `FirstAid.LOG.error(...)` **20 lần/giây/player**.
- **Hướng vá an toàn nhất:**
  - Đầu `runScaleLogic`: kiểm tra `float maxHealth = player.getMaxHealth(); if (Float.isNaN(maxHealth) || Float.isInfinite(maxHealth) || maxHealth <= 0F) return;`.
  - Ở cuối khối `if (prevScaleFactor != globalFactor)` (khi chạy phía server `!player.worldObj.isRemote`): gọi `scheduleResync()` để đồng bộ chắc chắn xuống client.

### `[S2 - MEDIUM]` 3.2. `DataWatcherWrapper` tương thích với mod gọi `setHealth` và mod tối ưu (`ArchaicFix` / `Hodgepodge`)
- **Vị trí:** `src/main/java/ichttt/mods/firstaid/common/DataWatcherWrapper.java:36-41, 90-95`
- **Phân tích:**
  1. Ở lines 90-95: khi bất kỳ mod nào gọi `player.setHealth(v)` với `v > player.getMaxHealth()`, FirstAid lập tức đặt `part.currentHealth = part.getMaxHealth()` cho cả 8 bộ phận nhưng **không gọi `scheduleResync()` / không gửi `MessageSyncDamageModel`**, gây lệch HUD client-server.
  2. Constructor gọi `super(player)` nên `DataWatcherWrapper` có một map `watchedObjects` rỗng riêng biệt trong khi dữ liệu thật nằm ở `parent`. Mọi phương thức public của `DataWatcher` đều đã delegate sang `parent`, nhưng nếu mod khác (hoặc ASM/Mixin tối ưu DataWatcher) đọc trực tiếp field `watchedObjects` bằng reflection/ASM trên `player.getDataWatcher()`, sẽ thấy map rỗng. *(Admin có thể tắt qua `watchSetHealth = false` nếu xảy ra xung đột).*
- **Hướng vá an toàn nhất:**
  - Gọi `damageModel.scheduleResync()` ngay sau vòng lặp hồi đầy ở lines 90-94.

### `[S2 - MEDIUM]` 3.3. `ArmorUtils.applyArmor` thiếu guard `NaN` từ `ISpecialArmor.ArmorProperties`
- **Vị trí:** `src/main/java/ichttt/mods/firstaid/common/util/ArmorUtils.java:93-109`
- **Phân tích:**
  Nếu một bộ giáp từ mod cài `ISpecialArmor` trả về `AbsorbRatio` hoặc `AbsorbMax` là `Double.NaN` (hoặc `Infinity`), `Math.min`/`Math.max` giữ nguyên `NaN`, dẫn đến `damage -= absorb` biến `damage` thành `NaN` và bị bỏ qua hoàn toàn ở `DamageablePart.damage` (đòn đánh mất tác dụng).
- **Hướng vá an toàn nhất:**
  - Kiểm tra `if (Double.isNaN(prop.AbsorbRatio) || Double.isInfinite(prop.AbsorbRatio))` và tương tự cho `prop.AbsorbMax` trước khi tính `scaledRatio` / `absorb`.

### `[CLEAR]` 3.4. An toàn `FakePlayer`, Mod Quái (`EnviroMine` / `Lycanites Mobs` / `Glenn's Gases`) & Công thức chế tạo (`RecipeSorter` / `Primal`)
- **`FakePlayer`:** `[CLEAR]` — `onEntityConstructing`, `onLivingHurt`, `onLivingHeal`, `onLivingDeath`, `onPlayerClone`, `onPlayerTick`, `onWorldTick`, `PlayerDataManager.*`, và `PotionPoisonPatched` đều kiểm tra `FakePlayer`. `FakePlayer` không bị gắn `IExtendedEntityProperties`, không bị bọc `DataWatcherWrapper`, và không gây NPE. *(Ghi chú nhỏ: `MorpheusHelper.java:123` không check `!(obj instanceof FakePlayer)` nhưng `PlayerDataManager.getDamageModel` trả `null` an toàn).*
- **`DamageSource` lạ (`damageType == null`, `0`, `NaN`) & Mob từ mod:** `[CLEAR]`
  - `EventHandler.onLivingHurt` xử lý an toàn `event.source == null` (fallback `DamageSource.generic`), `Float.isNaN(amountToDamage)` (cancel event), `amountToDamage <= 0F` (return sớm), và `/kill` (`>= 3.4028235E37F` / `Infinity`).
  - `FirstAidRegistryImpl.getDamageDistributionForSource` kiểm tra `source.damageType != null` trước khi tra `distributionMap` và bọc `try/catch` quanh mọi dynamic matcher.
  - Quái của `Lycanites Mobs` (thường kế thừa `EntityCreature` thay vì `EntityMob`) và khí độc `Glenn's Gases` / sát thương môi trường `EnviroMine` (`dehydration`, `thirst`, `heatstroke`, `hypothermia`, `frostbite` đã có mapping riêng ở `RegistryManager.java:118-121`) đều rơi về luồng phân phối an toàn, không NPE.
- **Công thức chế tạo (`RecipeSorter` & `Primal`):** `[CLEAR]`
  - `FirstAidItems.registerRecipes()` (`FirstAidItems.java:50-69`) chỉ dùng `ShapedOreRecipe` (đã được Forge đăng ký sẵn trong `RecipeSorter`) và `GameRegistry.addShapelessRecipe` (vanilla `ShapelessRecipes`) -> **0 cảnh báo `Unknown recipe class`**.
  - Bandage và Plaster dùng `Items.string` trực tiếp (không dùng OreDict `"string"`) + `Blocks.wool` wildcard, tránh đụng độ với dây thực vật/sợi (`twine`/`fiber`) của `Primal` và không trùng recipe vanilla.

---

## 4. Dedicated Server Isolation & Obfuscation Safety

### `[CLEAR]` 4.1. Dedicated Server Client Isolation (100% class ngoài `client/` và `ClientProxy.java`)
- Quét toàn bộ `src/main/java` ngoại trừ `ichttt/mods/firstaid/client/` và `ClientProxy.java`:
  - **0** import hoặc tham chiếu tới `net.minecraft.client.*`, `org.lwjgl.*`, `GuiScreen`, `KeyBinding`, `Minecraft.`.
  - `FirstAid.java:32` (`guiFactory`) là chuỗi tên class trong annotation `@Mod`; `@SidedProxy` tách biệt `ClientProxy` / `CommonProxy`.
  - `PlayerDamageModel.getMaxRenderSize()` và `CreativeTabs.getTabIconItem()` đều có `@SideOnly(Side.CLIENT)` và không kéo theo import client.

### `[CLEAR]` 4.2. Reflection & Stacktrace Obfuscation Safety (SRG / Reobfuscated)
Tất cả 6 tên SRG trong codebase đã được đối chiếu trực tiếp với `mcp_stable/12` (`fields.csv` & `methods.csv` của Forge `1.7.10-10.13.4.1614`):

| Vị trí | Biểu tượng Reflection / Stacktrace | Tên SRG đối chiếu | Kết quả |
| :--- | :--- | :--- | :---: |
| `DataWatcherWrapper.java:225` | `Entity.dataWatcher` | `field_70180_af` | `[CLEAR]` |
| `PlayerSizeHelper.java:174` | `EntityAITasks.executingTaskEntries` | `field_75780_b` | `[CLEAR]` |
| `EqualDamageDistribution.java:153` | `EntityLivingBase.applyPotionDamageCalculations` | `func_70672_c` | `[CLEAR]` |
| `PotionPoisonPatched.java:26` | `EntityLivingBase.getHurtSound` | `func_70621_aR` | `[CLEAR]` |
| `PotionPoisonPatched.java:27` | `EntityLivingBase.getSoundVolume` | `func_70599_aP` | `[CLEAR]` |
| `PotionPoisonPatched.java:28` | `EntityLivingBase.getSoundPitch` | `func_70647_i` | `[CLEAR]` |
| `EventHandler.java:186-196` | `FoodStats.class.getName()` trong stacktrace | Dùng class literal (không hardcode string) | `[CLEAR]` |
| `FirstAidPotion.java:76-86` | `Potion.potionTypes` | Tìm theo kiểu `Potion[].class` (obf-safe, Java 8 safe) | `[CLEAR]` |
| `MorpheusHelper.java:33-128` | `net.quetzi.morpheus.*` | Mod symbol (không obfuscate), bọc `try/catch(Throwable)` | `[CLEAR]` |

---

## 5. Chất lượng Bộ Test hiện tại (`src/test/java`)

### `[S2 - MEDIUM]` 5.1. Tồn tại các test chỉ grep chuỗi text trong file nguồn `.java` thay vì kiểm thử hành vi thực thi
- **Đánh giá tổng thể:**
  - Phần lớn test logic lõi (`DamageModelAndHealerTest`, `ArmorAndDispatchTest`, `CriticalAndHighRegressionTest`, `NetworkAndClientQueueTest`, `MorpheusHelperTest`, `DebuffAndConfigTest`, `Upgrade1122FeaturesTest`, `Parity1122DispatchAndArmorTest`) **là test hành vi thực thi thật** dùng `TestHarness` (`Unsafe` + `Bootstrap.func_151354_b()` + `CraftingManager` + `ByteBuf`), **không** phải mock rỗng luôn pass.
  - Tuy nhiên, có **3 file test** sử dụng phương pháp đọc text file nguồn (`Files.readAllBytes` / `readSource`) kết hợp `.contains(...)` hoặc regex cho các kịch bản lẽ ra phải test hành vi (hoặc dễ bị false-positive/false-negative khi refactor):
    1. **`src/test/java/ichttt/mods/firstaid/Parity1122UiTutorialConfigAndOpenGLTest.java`:**
       - Lines `115-118`: grep `ClientEventHandler.java` tìm `"!damageModel.hasTutorial"` và `"new GuiTutorial()"`.
       - Lines `145-153`: grep `GuiTutorial.java` bằng regex kiểm tra `doesGuiPauseGame()`.
       - Lines `307-360`: grep `ClientEventHandler.java`, `EventHandler.java`, `HUDHandler.java`, `GuiConfigScreen.java` cho Audit #5, #6, #17, #21.
       - Lines `401-409`: grep `ClientEventHandler.java` & `ClientProxy.java` tìm `"GuiIngameForge.renderHealth ="`.
       - Lines `453-504`: grep `GL11.` + `"try"`/`"finally"` + `"GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F)"` trên toàn bộ file client (chỉ cần file có bất kỳ 1 khối `try/finally` nào là pass, không kiểm chứng khối `GL11` cụ thể có nằm trong `try/finally` hay không!).
    2. **`src/test/java/ichttt/mods/firstaid/Parity1122LifecycleNetworkAndRegressionTest.java:132-147`:**
       - `testAuditHigh02_clientProxyHandleSyncDamageModelUpdatesInPlace` chỉ grep chuỗi `"PlayerDataManager.setDamageModel("` và `".deserializeNBT("` trong `ClientProxy.java` thay vì gọi thực thi logic update in-place.
    3. **`src/test/java/ichttt/mods/firstaid/PreReleaseAuditRegressionTest.java:86-96`:**
       - Phần kiểm tra `ClientProxy.handleUpdatePart` chỉ grep `"Float.isInfinite(currentHealth)"` và `"Math.min(damageablePart.getMaxHealth(), currentHealth)"` trong file nguồn `ClientProxy.java`.
- **Khoảng trống bao phủ cho Dedicated Server (chưa có test nào kiểm chứng):**
  - Chưa có test cho gói tin cắt cụt / 0-byte (`Unpooled.buffer(0)`) cho `MessageApplyHealingItem`, `MessageClientRequest` và các packet S2C.
  - Chưa có test chứng minh `IMessageHandler` không mutate state trực tiếp trên Netty thread (hoặc test đồng thời đa luồng).
  - Chưa có test cho `DataWatcherWrapper` khi sát thương gây chết HEAD/BODY (`player.onDeath` có được gọi hay không).
  - Chưa có test kiểm tra `PlayerDataManager.tutorialDone` có được xóa khi `PlayerLoggedOutEvent` hay không.
  - Chưa có test cho `FakePlayer` đi qua `EventHandler.onEntityConstructing` / `onLivingHurt` / `onLivingHeal` / `onPlayerTick`.
- **Hướng vá an toàn nhất:**
  - Giữ lại các static scan thực sự hợp lý (như `DedicatedServerSafetyAndAssetsTest` quét client imports & integrity assets/lang), nhưng thay các test grep logic (như `ClientProxy.handleSyncDamageModel`, `ClientProxy.handleUpdatePart`, `onConfigChanged`) bằng test gọi trực tiếp helper tách khỏi `Minecraft.getMinecraft()` hoặc test hành vi thật.
  - Bổ sung nhóm test regression cho Dedicated Server: 0-byte packet decoding, `MessageApplyHealingItem` dead/cooldown/activeHealer guards, `REQUEST_REFRESH` rate-limit, `tutorialDone` logout cleanup, `FakePlayer` isolation, và `DataWatcherWrapper` lethal kill -> `onDeath`.
