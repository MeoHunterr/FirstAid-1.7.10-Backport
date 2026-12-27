# FirstAid 1.12.2 Blind Specification (`ref1.12.2/src/main`, v1.6.22)

> Tài liệu này được biên soạn **hoàn toàn mù** (chỉ đọc `ref1.12.2/src/main`, không tham chiếu `src/main`) nhằm làm chuẩn đối chiếu parity chính xác từng hằng số, công thức và nhánh điều kiện cho bản backport 1.7.10.

---

## 1. Hệ thống máu 8 bộ phận, Cap, `scaleMaxHealth` và Điều kiện chết

### 1.1. Danh sách 8 bộ phận (`EnumPlayerPart`)

Thứ tự khai báo, `id` (`ordinal() + 1`), slot giáp và lân cận (`getNeighbours()` theo thứ tự `Down -> Up -> Left -> Right`):

| Enum | `id` | `EntityEquipmentSlot` | `maxHealth` mặc định (range `[2, 12]`) | `canCauseDeath` mặc định | Neighbours (theo thứ tự) |
| --- | --- | --- | --- | --- | --- |
| `HEAD` | `1` | `HEAD` | `4` | `true` (`causeDeathHead`) | `[BODY]` |
| `LEFT_ARM` | `2` | `CHEST` | `4` | `false` | `[BODY]` |
| `LEFT_LEG` | `3` | `LEGS` | `4` | `false` | `[LEFT_FOOT, BODY, RIGHT_LEG]` |
| `LEFT_FOOT` | `4` | `FEET` | `4` | `false` | `[LEFT_LEG, RIGHT_FOOT]` |
| `BODY` | `5` | `CHEST` | `6` | `true` (`causeDeathBody`) | `[LEFT_LEG, RIGHT_LEG, HEAD, LEFT_ARM, RIGHT_ARM]` |
| `RIGHT_ARM` | `6` | `CHEST` | `4` | `false` | `[BODY]` |
| `RIGHT_LEG` | `7` | `LEGS` | `4` | `false` | `[RIGHT_FOOT, BODY, LEFT_LEG]` |
| `RIGHT_FOOT` | `8` | `FEET` | `4` | `false` | `[RIGHT_LEG, LEFT_FOOT]` |

- Tổng `maxHealth` mặc định: `4*7 + 6 = 34`.
- `CommonUtils.ARMOR_SLOTS`: `[0]=FEET, [1]=LEGS, [2]=CHEST, [3]=HEAD`.
- `slotToParts`:
  - `HEAD` -> `[HEAD]`
  - `CHEST` -> `[LEFT_ARM, RIGHT_ARM, BODY]`
  - `LEGS` -> `[LEFT_LEG, RIGHT_LEG]`
  - `FEET` -> `[LEFT_FOOT, RIGHT_FOOT]`

### 1.2. Cap `maxHealth` và `absorption` (`DamageablePart`)

- **`setMaxHealth(int maxHealth)`**:
  - Nếu `FirstAidConfig.capMaxHealth == true` và `maxHealth > 12` -> clamp xuống `12` (6 tim).
  - Hard cap bất kể `capMaxHealth`: nếu `maxHealth > 128` -> clamp xuống `128` (64 tim).
  - Minimum cap: `this.maxHealth = Math.max(2, maxHealth)`.
  - Clamp máu hiện tại: `this.currentHealth = Math.min(currentHealth, this.maxHealth)`.
- **`setAbsorption(float absorption)`**:
  - Nếu `FirstAidConfig.capMaxHealth == true` và `absorption > 4F` -> clamp xuống `4F` (2 tim).
  - Hard cap bất kể `capMaxHealth`: nếu `absorption > 32F` -> clamp xuống `32F` (16 tim).
  - `this.absorption = absorption`.
  - `currentHealth = Math.min(maxHealth + absorption, currentHealth)`.
- **`PlayerDamageModel.setAbsorption(float absorption)`**:
  - Chia đều cho 8 bộ phận: `newAbsorption = absorption / 8F`, rồi gọi `part.setAbsorption(newAbsorption)` trên cả 8 bộ phận.
- **`PlayerDamageModel.getAbsorption()`**:
  - Tổng `part.getAbsorption()` của cả 8 bộ phận.
- **`DamageablePart.damage(amount, player, applyDebuff, minHealth)`**:
  - Nếu `amount <= 0F` -> trả về `0F`.
  - Nếu `minHealth > maxHealth` -> ném `IllegalArgumentException`.
  - Lưu `origAmount = amount`.
  - Nếu `absorption > 0`:
    - `amount = Math.abs(Math.min(0, absorption - origAmount))`
    - `absorption = Math.max(0, absorption - origAmount)`
  - `notFitting = Math.abs(Math.min(minHealth, currentHealth - amount) - minHealth)`
  - `currentHealth = Math.max(minHealth, currentHealth - amount)`
  - Nếu `applyDebuff`: gọi `debuff.handleDamageTaken(origAmount - notFitting, currentHealth / maxHealth, (EntityPlayerMP) player)` (lưu ý dùng `origAmount - notFitting`, tức bao gồm cả sát thương bị hấp thụ bởi absorption).
  - Trả về `notFitting`.
- **`DamageablePart.heal(amount, player, applyDebuff)`**:
  - Nếu `amount <= 0F` -> trả về `0F`.
  - `notFitting = Math.abs(Math.min(0F, maxHealth - (currentHealth + amount)))`
  - `currentHealth = Math.min(maxHealth, currentHealth + amount)`
  - Nếu `applyDebuff`: gọi `debuff.handleHealing(amount - finalNotFitting, currentHealth / maxHealth, (EntityPlayerMP) player)`.
  - Trả về `notFitting`.

### 1.3. Công thức `scaleMaxHealth` (`PlayerDamageModel.runScaleLogic`)

Chỉ chạy khi `FirstAidConfig.scaleMaxHealth == true`:
1. `float globalFactor = player.getMaxHealth() / 20F;`
2. Chỉ thực thi nếu `prevScaleFactor != globalFactor` (cuối hàm luôn gán `prevScaleFactor = globalFactor`).
3. **Stage 1 (Distribution)** — duyệt 8 bộ phận theo thứ tự `id 1..8`:
   - `float floatResult = ((float) part.initialMaxHealth) * globalFactor;`
   - `expectedNewMaxHealth += floatResult;`
   - `int result = (int) floatResult;`
   - Nếu `result % 2 == 1` (lẻ):
     - Nếu `part.currentHealth < part.getMaxHealth()` và `reduced < 4` -> `result--`, `reduced++`
     - Else if `part.currentHealth > part.getMaxHealth()` và `added < 4` -> `result++`, `added++`
     - Else if `reduced > added` -> `result++`, `added++`
     - Else -> `result--`, `reduced++`
   - `newMaxHealth += result;`
   - `part.setMaxHealth(result);`
4. **Stage 2 (Correcting)** — nếu `Math.abs(expectedNewMaxHealth - newMaxHealth) >= 2F`:
   - Sắp xếp 8 bộ phận theo `getMaxHealth()` tăng dần (`Comparator.comparingInt(AbstractDamageablePart::getMaxHealth)`).
   - Duyệt từng bộ phận:
     - Nếu `expectedNewMaxHealth > newMaxHealth`: `part.setMaxHealth(maxHealth + 2); newMaxHealth += (part.getMaxHealth() - maxHealth);`
     - Else if `expectedNewMaxHealth < newMaxHealth`: `part.setMaxHealth(maxHealth - 2); newMaxHealth -= (maxHealth - part.getMaxHealth());`
     - Dừng sớm khi `Math.abs(expectedNewMaxHealth - newMaxHealth) < 2F`.

### 1.4. Tính máu vanilla (`calculateNewCurrentHealth`) và Điều kiện chết (`isDead`)

- **`noCritical = !FirstAidConfig.damageSystem.causeDeathBody && !FirstAidConfig.damageSystem.causeDeathHead`**.
- **`calculateNewCurrentHealth(EntityPlayer player)`**:
  - Nếu `noCritical == true` -> ép `mode = AVERAGE_ALL`.
  - `AVERAGE_ALL`: `(sum(part.currentHealth) / getCurrentMaxHealth()) * player.getMaxHealth()`.
  - `AVERAGE_CRITICAL`: `(sum(critical.currentHealth) / sum(critical.maxHealth)) * player.getMaxHealth()`.
  - `MIN_CRITICAL`: chọn critical part có `part.currentHealth` nhỏ nhất (`< lowest`), tính `(minimal.currentHealth / minimal.getMaxHealth()) * player.getMaxHealth()`.
  - `CRITICAL_50_PERCENT_OTHER_50_PERCENT`: `(((sum(critical.cur)/sum(critical.max)) + (sum(normal.cur)/sum(normal.max))) / 2) * player.getMaxHealth()`.
- **`isDead(@Nullable EntityPlayer player)`**:
  1. Kiểm tra PlayerRevive (`IRevival`): nếu `!revival.isHealty() && !revival.isDead()` -> `waitingForHelp = true; return true;`; else if `this.waitingForHelp` -> `return true;`.
  2. Nếu `player != null && (player.isDead || player.getHealth() <= 0F)` -> `return true;`.
  3. Nếu `noCritical == true`: chết **khi và chỉ khi** TẤT CẢ 8 bộ phận đều `currentHealth <= 0`.
  4. Nếu `noCritical == false`: chết **khi và chỉ khi** CÓ ÍT NHẤT 1 bộ phận có `part.canCauseDeath == true && part.currentHealth <= 0`.
- **`CommonUtils.killPlayer`**:
  - Nếu `source != null && FirstAidConfig.externalHealing.allowOtherHealingItems`: gọi `player.checkTotemDeathProtection(source)` (với `DataManagerWrapper.toggleTracking(false)`). Nếu totem cứu -> mọi bộ phận `canCauseDeath` có `currentHealth = Math.max(part.currentHealth, 1F)`, đồng bộ `MessageSyncDamageModel(damageModel, false)` và return.
  - Nếu có PlayerRevive -> `revival.startBleeding(player, source)`.
  - Ngược lại -> đặt `EntityPlayer.HEALTH = 0F` qua `set_impl`.
- **`revivePlayer`**: đặt `player.isDead = false`, với mọi bộ phận `(part.canCauseDeath || noCritical) && part.currentHealth <= 0F` -> `part.currentHealth = 1F`, gửi `MessageSyncDamageModel(this, true)`.
- **Special instant-kill trong `EventHandler.onLivingHurt`**:
  - Nếu `amountToDamage == Float.MAX_VALUE || Float.isNaN(amountToDamage) || amountToDamage == Float.POSITIVE_INFINITY` -> đặt toàn bộ 8 bộ phận `currentHealth = 0F`, gửi `MessageSyncDamageModel(damageModel, false)`, cancel event và gọi `CommonUtils.killPlayer`.
  - `addStat = amountToDamage < 3.4028235E37F`.

---

## 2. Bảng mapping `DamageSource`, thứ tự ưu tiên phân bổ & logic tràn sát thương

### 2.1. Bảng mapping tĩnh và động (`RegistryManager.registerDefaults()`)

| `DamageSource` | Loại phân bổ | `hardMode = false` | `hardMode = true` |
| --- | --- | --- | --- |
| `FALL` (`"fall"`), `HOT_FLOOR` (`"hotFloor"`) | Static `StandardDamageDistribution` | Layer 1: `FEET` (`LEFT_FOOT, RIGHT_FOOT`) -> Layer 2: `LEGS` (`LEFT_LEG, RIGHT_LEG`); `shuffle=false`, `doNeighbours=true` | Giống `hardMode = false` |
| `ANVIL` (`"anvil"`) | Static `StandardDamageDistribution` | Layer 1: `HEAD` (`HEAD`); `shuffle=false`, `doNeighbours=true` | Giống `hardMode = false` |
| `LIGHTNING_BOLT` (`"lightningBolt"`) | Static `StandardDamageDistribution` | Layer 1: `HEAD` (`HEAD`), Layer 2: `CHEST` (`LEFT_ARM, RIGHT_ARM`); `shuffle=true` (`ignoreOrder`), `doNeighbours=true` | Giống `hardMode = false` |
| `MAGIC` (`"magic"`) | Static `RandomDamageDistribution` | `ANY_KILL` (`nearestFirst=false, tryNoKill=false`) | Giống `hardMode = false` |
| `STARVE` (`"starve"`) | Static | `RandomDamageDistribution.ANY_NOKILL` (`nearestFirst=false, tryNoKill=true`) | `StandardDamageDistribution`: Layer 1 `CHEST` (`BODY`), `shuffle=false`, `doNeighbours=false` (`disableNeighbourRestDistribution`) |
| `DROWN` (`"drown"`) | Static | `RandomDamageDistribution.ANY_NOKILL` (`nearestFirst=false, tryNoKill=true`) | `StandardDamageDistribution`: Layer 1 `CHEST` (`BODY`), Layer 2 `HEAD` (`HEAD`), `shuffle=true` (`ignoreOrder`), `doNeighbours=false` (`disableNeighbourRestDistribution`) |
| `IN_WALL` (`"inWall"`), `CRAMMING` (`"cramming"`) | Static `RandomDamageDistribution` | `ANY_NOKILL` (`nearestFirst=false, tryNoKill=true`) | Giống `hardMode = false` |
| `DamageSource::isExplosion` | Dynamic `EqualDamageDistribution` | `tryNoKill=false`, `reductionMultiplier=0.8F` | Giống `hardMode = false` |
| Poison (`PotionPoisonPatched`) | Trực tiếp trong `performEffect` | `RandomDamageDistribution.ANY_NOKILL`, `damage=1.0F`, `source=DamageSource.MAGIC`, `addStat=true`, `redistributeIfLeft=false` (chỉ khi `causeDeathBody \|\| causeDeathHead`) | Giống `hardMode = false` |
| Fallback (không khớp static/dynamic/projectile/melee) | `RandomDamageDistribution.getDefault()` | `useFriendlyRandomDistribution ? NEAREST_NOKILL : NEAREST_KILL` | Giống `hardMode = false` |

### 2.2. Thứ tự ưu tiên chọn phân bổ trong `EventHandler.onLivingHurt`

1. Tra `FirstAidRegistryImpl.INSTANCE.getDamageDistributionForSource(source)`:
   - Tìm trong `distributionsStatic` theo `source.damageType` (String key).
   - Nếu `null`, duyệt `distributionsDynamic` theo thứ tự đăng ký, trả về phần tử đầu tiên khớp `predicate.test(source)`.
2. Nếu `source.isProjectile()`:
   - Lấy và xóa `HIT_LIST.remove(player)` (được ghi ở `ProjectileImpactEvent` priority `LOWEST`).
   - Nếu có kết quả: gọi `PlayerSizeHelper.getSlotTypeForProjectileHit(entityProjectile, player)`.
   - Nếu `slot != null`: **Ghi đè** `damageDistribution = new StandardDamageDistribution(singletonList(Pair.of(slot, getPartArrayForSlot(slot))), false, true)`.
     - Hộp tỉ lệ Y (`NORMAL_BOXES`): `FEET=[0.0, 0.15]`, `LEGS=[0.15, 0.45]`, `CHEST=[0.45, 0.8]`, `HEAD=[0.8, 1.0]`.
     - Hộp tỉ lệ Y (`SNEAKING_BOXES`): `FEET=[0.0, 0.15]`, `LEGS=[0.15, 0.4]`, `CHEST=[0.4, 0.75]`, `HEAD=[0.75, 1.0]`.
     - Inflation steps cho projectile raytrace: `{0.01F, 0.1F, 0.2F, 0.3F}`, chọn slot gần `oldPosition` nhất.
3. Nếu `damageDistribution == null`:
   - Gọi `PlayerSizeHelper.getMeleeDistribution(player, source)`:
     - Chỉ áp dụng nếu `causingEntity != null && causingEntity == immediateSource && causingEntity instanceof EntityMob`, `mob.getAttackTarget() == player`, và có task `EntityAIAttackMelee` đang `using`.
     - `modAABB = mobAABB.grow(mob.width * 2F + player.width, 0, mob.width * 2F + player.width)`.
     - Tìm các slot có `partAABB` giao với `modAABB`. Nếu rỗng nhưng `player.posY > mob.posY && (player.posY - mob.posY) < mob.width * 2F` -> thêm `FEET`.
     - Nếu `allowedParts` không rỗng và **không** chứa cả 4 slot -> trả về `new StandardDamageDistribution(list, true, true)`.
   - Nếu vẫn `null` -> `RandomDamageDistribution.getDefault()`.

### 2.3. Pipeline `DamageDistribution.handleDamageTaken` & Logic tràn sát thương

1. Snapshot `beforeCache = damageModel.serializeNBT()`.
2. Nếu `!damageDistribution.skipGlobalPotionModifiers()`:
   - `damage = ArmorUtils.applyGlobalPotionModifiers(player, source, damage)`.
3. Nếu `damage != 0.0F`:
   - `player.addExhaustion(source.getHungerDamage())`
   - `player.getCombatTracker().trackDamage(source, player.getHealth(), damage)`
4. Gọi `float left = damageDistribution.distributeDamage(damage, player, source, addStat)`:
   - **Trong `DamageDistribution.distributeDamage` (cho `Standard` & `Random`)**:
     - Nếu `damage <= 0F` -> trả về `0F`.
     - Duyệt từng layer `(slot, parts)` trong `getPartList()`:
       - Chỉ xử lý layer nếu có ít nhất 1 part có `currentHealth > minHealth(player, part)`.
       - `originalDamage = damage`.
       - `damage = ArmorUtils.applyArmor(player, stackInSlot, source, damage, slot)` (nếu `<= 0F` -> return `0F`).
       - `damage = ArmorUtils.applyEnchantmentModifiers(player, slot, source, damage)` (nếu `<= 0F` -> return `0F`).
       - `damage = ForgeHooks.onLivingDamage(player, source, damage)` (nếu `<= 0F` -> return `0F`).
       - `dmgAfterReduce = damage`.
       - `damage = distributeDamageOnParts(damage, damageModel, parts, player, addStat)`:
         - Shuffle các part trong layer, với từng part trừ `part.damage(damage, player, !morphineActive, minHealth)`, gửi `MessageUpdatePart`, cộng stat `Math.round(dmgDone * 10.0F)` nếu `addStat`.
       - Nếu `damage == 0F` -> break.
       - Quy đổi ngược sát thương dư về sát thương thô trước giáp cho vòng tiếp theo:
         - `absorbFactor = originalDamage / dmgAfterReduce`
         - `damageDistributed = dmgAfterReduce - damage`
         - `damage = originalDamage - (damageDistributed * absorbFactor)`
   - **Neighbor overflow trong `StandardDamageDistribution.distributeDamage`**:
     - Sau `super.distributeDamage`, nếu `rest > 0 && doNeighbours`:
       - `blockedParts` = `this.blockedParts` hợp với tất cả các part thuộc `this.partList`.
       - Duyệt ngược layer `i = partList.size() - 1` về `0`:
         - Gom tất cả `part.getNeighbours()` của layer `i`, loại bỏ `blockedParts`.
         - Nếu không rỗng: shuffle danh sách neighbour, gom theo `neighbour.slot` (dùng `LinkedHashMap`), tạo `StandardDamageDistribution(neighbourDistributions, false, true, blockedParts)` đệ quy phân bổ `rest`.
         - Nếu `rest <= 0F` -> break; ngược lại cập nhật `blockedParts = remainingDistribution.blockedParts` và tiếp tục.
   - **Trong `RandomDamageDistribution`**:
     - `minHealth`: trả về `1F` nếu `tryNoKill && playerPart.canCauseDeath`, ngược lại `0F`.
     - `nearestFirst == true`: chọn `startValue = rand.nextInt(4)`, `up = rand.nextBoolean()`, duyệt tuần tự 4 slot qua `ARMOR_SLOTS[(abs(i - (up ? 0 : 3)) + startValue) % 4]`.
     - `nearestFirst == false`: shuffle cả 4 armor slot, mỗi slot shuffle các part bên trong.
   - **Trong `EqualDamageDistribution`** (`skipGlobalPotionModifiers() == true`):
     - `reduceDamage`: duyệt cả 4 `ARMOR_SLOTS` gọi `ArmorUtils.applyArmor` nối tiếp; sau đó gọi vanilla `EntityLivingBase.applyPotionDamageCalculations`; tính `reduction = originalDamage - damage`; nếu `reduction > 0F` thì `reduction *= reductionMultiplier` (với explosion là `0.8F`); `damage = originalDamage - reduction`; gọi `ForgeHooks.onLivingDamage`.
     - `distributeOnParts`: lặp tối đa 50 vòng, chia `damageLeft / divCount` (khởi đầu `divCount = 8`) cho mọi part có `currentHealth > 0F` (với `minHealth = tryNoKillThisRound ? 1F : 0F`), dừng khi `prevDamageLeft == damageLeft`.
     - Nếu `damageLeft > 0F && tryNoKill`: chạy lại `distributeOnParts(damage, damageModel, player, false)`.
     - Gửi `MessageSyncDamageModel(damageModel, false)`, cộng `StatList.DAMAGE_TAKEN`.
5. **Fallback redistribution khi `left > 0 && redistributeIfLeft`**:
   - `boolean hasTriedNoKill = (damageDistribution == NEAREST_NOKILL || damageDistribution == ANY_NOKILL);`
   - `damageDistribution = hasTriedNoKill ? NEAREST_KILL : RandomDamageDistribution.getDefault();`
   - `left = damageDistribution.distributeDamage(left, player, source, addStat);`
   - Nếu `left > 0 && !hasTriedNoKill`:
     - `damageDistribution = NEAREST_KILL;`
     - `left = damageDistribution.distributeDamage(left, player, source, addStat);`
6. Post `FirstAidLivingDamageEvent(player, damageModel, before, source, left)`: nếu bị cancel -> khôi phục `damageModel.deserializeNBT(beforeCache)` và return `0F`.
7. Nếu `damageModel.isDead(player)` -> gọi `CommonUtils.killPlayer(damageModel, player, source)`.

---

## 3. Giáp cục bộ (`LocationalArmor`), Enchantment, Resistance và Trừ độ bền giáp

### 3.1. Hệ số giáp cục bộ (`FirstAidConfig.LocationalArmor` & `ArmorUtils`)

Công thức biến đổi cho `rawArmor > 0D` (nếu `<= 0D` trả về `0D`):
- `modifiedArmor = rawArmor * armorMultiplier(slot) + armorOffset(slot)`
- `modifiedToughness = rawToughness * toughnessMultiplier(slot) + toughnessOffset(slot)`

| Slot | `armorMultiplier` (range `[1, 16]`) | `armorOffset` (range `[0, 4]`) | `toughnessMultiplier` (range `[1, 16]`) | `toughnessOffset` (range `[0, 4]`) |
| --- | --- | --- | --- | --- |
| `HEAD` | `6.0` | `1.0` | `4.0` | `0.0` |
| `CHEST` | `2.5` | `0.0` | `3.0` | `0.0` |
| `LEGS` | `3.0` | `0.0` | `3.0` | `0.0` |
| `FEET` | `6.0` | `0.0` | `3.5` | `0.0` |

- **Global rest attribute (`getGlobalRestAttribute`)**:
  - Tính hiệu `diff = player.getEntityAttribute(attr).getAttributeValue() - sum(armorSlotAttributes + qualityTools)`.
  - Nếu `!DoubleMath.fuzzyEquals(sum, all, 0.001D)`: cộng `diff` vào `totalArmor` / `totalToughness` của mọi slot (phân bổ giáp/toughness từ hiệu ứng/phụ kiện ngoài giáp).
- **Trình tự trong `ArmorUtils.applyArmor`**:
  1. Kiểm tra `unblockable = source.isUnblockable()`. Nếu `unblockable && item instanceof ISpecialArmor` -> gọi `handleUnblockableDamage`. Nếu vẫn `unblockable` -> return `damage`.
  2. Nếu `item instanceof ISpecialArmor`: cộng `prop.Armor` và `prop.Toughness`.
  3. Else if `item instanceof ItemArmor`: tạo `prop = new ArmorProperties(0, 0, Integer.MAX_VALUE)` với `prop.Armor = armor.damageReduceAmount`, `prop.Toughness = armor.toughness`.
  4. Nếu `item instanceof ItemArmor` (kể cả khi cũng là `ISpecialArmor`): cộng thêm `getArmor(stack, slot, true)` và `getArmorToughness(stack, slot, true)`.
  5. Nếu `prop != null`:
     - Áp `applyArmorModifier` & `applyToughnessModifier`.
     - `ratio = prop.AbsorbRatio * getArmorMultiplier(slot)`.
     - `absorb = damage * ratio`.
     - Nếu `absorb > 0`: `itemDamage = (int) Math.max(1, absorb)`; nếu `ISpecialArmor` -> `damageArmor(...)`, ngược lại `stack.damageItem(itemDamage, entity)`.
     - `damage -= (damage * ratio)`.
  6. Cộng `getGlobalRestAttribute` cho `ARMOR` và `ARMOR_TOUGHNESS`.
  7. Nếu `damage > 0 && (totalArmor > 0 || totalToughness > 0)`:
     - **Công thức trừ độ bền giáp**: `double armorDamage = Math.max(1.0F, damage);` -> nếu `item instanceof ItemArmor` gọi `itemStack.damageItem((int) armorDamage, entity);` (lưu ý: không chia 4 như vanilla `damageArmor`!).
     - Áp công thức giảm sát thương (`CombatRules.getDamageAfterAbsorb` trên 1.12.2; trên 1.7.10 dùng công thức tuyến tính `(25 - min(20, armor)) / 25`).

### 3.2. `EnchantmentHandling` (`ArmorUtils.applyEnchantmentModifiers`)

- Nếu `source.isDamageAbsolute()` -> return `damage`.
- Chế độ `FirstAidConfig.enchantmentHandling.armorEnchantmentMode`:
  - Mặc định: `LOCAL_ENCHANTMENTS`.
  - `LOCAL_ENCHANTMENTS`: chỉ đọc enchantment trên `player.getItemStackFromSlot(slot)`.
    - Với từng enchantment trên stack:
      - `val = enchantment.calcModifierDamage(lvl, source)`.
      - `multiplier = FirstAidConfig.enchantmentHandling.enchantmentMultiplier` (mặc định `4`, range `[1, 4]`).
      - Tra bảng override `overrideEntries.resourceLocation` / `overrideEntries.multiplierOverride` (mặc định: `["minecraft:feather_falling"]` -> `[1]`, khớp chính xác chuỗi registry name).
      - Cộng dồn `ret += val * multiplier`.
  - `GLOBAL_ENCHANTMENTS`: gọi `EnchantmentHelper.getEnchantmentModifierDamage(player.getArmorInventoryList(), source)` (tổng trên cả 4 mảnh giáp, không nhân multiplier).
- Nếu `k > 0`: `damage = CombatRules.getDamageAfterMagicAbsorb(damage, (float) k)` (tức `f = clamp(k, 0, 20); damage * (1.0F - f / 25.0F)`).

### 3.3. `resistanceReductionPercentPerLevel` (`ArmorUtils.applyGlobalPotionModifiers`)

- Nếu `source.isDamageAbsolute()` -> return `damage`.
- Nếu `player.isPotionActive(MobEffects.RESISTANCE) && source != DamageSource.OUT_OF_WORLD`:
  - `i = (amplifier + 1) * FirstAidConfig.externalHealing.resistanceReductionPercentPerLevel` (mặc định `20`, range `[1, 40]`).
  - `j = 100 - i`.
  - `damage = (damage * (float) j) / 100.0F`.
- Nếu `damage <= 0.0F` -> return `0.0F`.

---

## 4. Hồi máu (`PartHealer`, Items, `HealthDistribution`, Sleep, Natural Regen) và Debuffs

### 4.1. `PartHealer` và Vật phẩm hồi phục

- **`PartHealer(int ticksPerHeal, int maxHeal, ItemStack stack)`**:
  - `ticksPassed = 0`, `heals = 0`.
  - `hasFinished()`: `heals >= maxHeal`.
  - `tick()`:
    - Nếu `hasFinished()` -> return `false`.
    - `ticksPassed++`.
    - Nếu `ticksPassed >= ticksPerHeal`: `ticksPassed = 0; heals++; return true;`.
    - Ngược lại return `false`.
  - Trong `DamageablePart.tick`: khi `activeHealer.tick()` trả `true` -> `heal(1F, player, !world.isRemote)`; sau đó nếu `activeHealer.hasFinished()` -> `activeHealer = null`.
- **Thông số vật phẩm mặc định**:
  - **`firstaid:bandage`**:
    - `maxStackSize = 16`
    - `totalHeals = 4` (2 tim, range `[1, 127]`)
    - `secondsPerHeal = 18` -> `ticksPerHeal = 360` ticks (range `[1, 32767]`)
    - `applyTime = 2500` ms (range `[0, 16000]`)
    - Công thức: shaped `"S S" / "WWW" / "S S"` (`S` = ore `"string"`, `W` = bất kỳ wool meta `0..15`).
  - **`firstaid:plaster`**:
    - `maxStackSize = 16`
    - `totalHeals = 2` (1 tim)
    - `secondsPerHeal = 22` -> `ticksPerHeal = 440` ticks
    - `applyTime = 3000` ms
    - Công thức: shaped `"SS" / "WW"` (`S` = ore `"string"`, `W` = bất kỳ wool meta `0..15`).
  - **`firstaid:morphine`**:
    - `maxStackSize = 16`
    - `getItemUseAction = EnumAction.EAT`
    - `getMaxItemUseDuration = 40` ticks (2 giây)
    - Thời lượng hiệu ứng `getRandMorphineDuration()`: `(rand.nextInt(5) * 20 * 15) + 20 * 210` = `[4200, 5400]` ticks (210s đến 270s, bước 15s, hiển thị tooltip `"3:30-4:30"`).
    - Potion `firstaid:morphine`: `isBadEffect = false`, `liquidColor = 0xDDD`, `setBeneficial()`, `getCurativeItems()` trả về list rỗng (sữa không xóa được!).
    - Tác dụng: khi đang có hiệu ứng `MORPHINE`, vô hiệu hóa mọi debuff (không gọi `debuff.handleDamageTaken` khi nhận damage, không tick `part` debuffs và `sharedDebuffs`).
    - Công thức: shapeless `1 glass_bottle + 2 fermented_spider_eye`.

### 4.2. `HealthDistribution`, `sleepHealing`, `naturalRegeneration` và External Healing

- **`HealthDistribution.manageHealth(health, damageModel, player, sendChanges, distribute)`**:
  - `toHeal = distribute ? health / 8F : health`.
  - Shuffle danh sách 8 bộ phận bằng `player.world.rand`.
  - Nếu `distribute == true`: sort tăng dần theo lượng máu thiếu `part.getMaxHealth() - part.currentHealth` (bộ phận ít tổn thương nhất được hồi trước để phần dư dồn đều sang bộ phận tổn thương nặng hơn).
  - Duyệt `i = 0..7`:
    - `diff = toHeal - part.heal(toHeal, player, !player.world.isRemote)`
    - `diff = Math.round(diff * 10000.0F) / 10000.0F`
    - `healingDone[part.part.id - 1] = diff`
    - `health -= diff`
    - Nếu `distribute`: nếu `i < 7` -> `toHeal = health / (7F - i)`.
    - Nếu `!distribute`: `toHeal -= diff`; nếu `toHeal <= 0` -> `break`.
  - Nếu `sendChanges`: gửi `MessageAddHealth(healingDone)` (hoặc `damageModel.scheduleResync()` nếu connection chưa sẵn sàng).
  - `distributeHealth(...)` gọi với `distribute = true`; `addRandomHealth(...)` gọi với `distribute = false`.
- **`sleepHealing`**:
  - `FirstAidConfig.externalHealing.sleepHealPercentage = 0.07D` (range `[0.0, 1.0]`).
  - Trong `EventHandler.tickWorld` (phase `START`): nếu `sleepHealPercentage > 0D`, server world và `areAllPlayersAsleep()` -> gọi `damageModel.sleepHeal(player)`. (Cũng hỗ trợ Morpheus qua `MorpheusHelper`).
  - `PlayerDamageModel.sleepHeal(player)`: nếu `sleepBlockTicks > 0` -> return; ngược lại gọi `CommonUtils.healPlayerByPercentage(sleepHealPercentage, this, player)` và đặt `sleepBlockTicks = 20` (giảm 1 mỗi player tick).
  - `CommonUtils.healPlayerByPercentage`: `healValue = Math.round(damageModel.getCurrentMaxHealth() * percentage)`, gọi `HealthDistribution.manageHealth(healValue, damageModel, player, true, false)` (`distribute = false`, random part).
- **`naturalRegeneration` và `EventHandler.onHeal` (`LivingHealEvent`, priority `LOW`)**:
  - `WorldEvent.Load`: đặt gamerule `"naturalRegeneration"` = `Boolean.toString(FirstAidConfig.externalHealing.allowNaturalRegeneration)` (mặc định `false`).
  - `LivingHealEvent`: luôn `event.setCanceled(true)` với player có damage model.
  - Nếu `world.isRemote || !allowOtherHealingItems` (mặc định `true`) -> return.
  - Nếu stack trace chứa `FoodStats`: nếu `allowNaturalRegeneration == true` -> `amount *= (float) naturalRegenMultiplier` (mặc định `0.5D`, range `[0, 20]`).
  - Ngược lại (potion / item hồi máu ngoài): `amount *= (float) otherRegenMultiplier` (mặc định `0.75D`, range `[0, 20]`).
  - Gọi `HealthDistribution.distributeHealth(amount, player, true)`.
- **`DataManagerWrapper` (`watchSetHealth = true`)**:
  - Nếu `set(HEALTH, aFloat)` trên server:
    - Nếu `aFloat > player.getMaxHealth()` -> hồi đầy cả 8 bộ phận (`currentHealth = maxHealth`).
    - Nếu `watchSetHealth && !isWaitingForHelp && finite && aFloat > 0`: tính `healed = aFloat - orig`. Nếu `abs(healed) > 0.001`:
      - `healed < 0`: `DamageDistribution.handleDamageTaken(RandomDamageDistribution.getDefault(), model, -healed, player, DamageSource.MAGIC, true, true)`.
      - `healed > 0`: `HealthDistribution.addRandomHealth(healed, player, true)`.

### 4.3. Hệ thống Debuff (On-hit, Constant, Shared)

#### Bảng ngưỡng & cấp độ mặc định (`FirstAidConfig.Debuffs` & `RegistryManager`)

| Slot (`EnumDebuffSlot`) | Potion | Loại | Enable mặc định | Âm thanh | Ngưỡng mặc định | Giá trị mặc định |
| --- | --- | --- | --- | --- | --- | --- |
| `HEAD` (`HEAD`) | `blindness` | `OnHitDebuff` | `true` | `firstaid:debuff.heartbeat` | `damageTaken = [2F, 1F]` | `debuffLength = [160, 80]` ticks (`8*20`, `4*20`) |
| `HEAD` (`HEAD`) | `nausea` | `OnHitDebuff` | `true` | `null` | `damageTaken = [3F, 2F]` | `debuffLength = [320, 240]` ticks (`16*20`, `12*20`) |
| `BODY` (`BODY`) | `nausea` | `OnHitDebuff` | `true` | `null` | `damageTaken = [4F, 2F]` | `debuffLength = [320, 160]` ticks (`16*20`, `8*20`) |
| `BODY` (`BODY`) | `weakness` | `ConstantDebuff` | `true` | `null` | `healthPercentageLeft = [0.25F, 0.50F]` | `debuffStrength = [2, 1]` (amplifier `1, 0`) |
| `ARMS` (`LEFT_ARM, RIGHT_ARM`) | `mining_fatigue` | `SharedDebuff(ConstantDebuff)` | `true` | `null` | `healthPercentageLeft = [0.25F, 0.50F, 0.75F]` | `debuffStrength = [3, 2, 1]` (amplifier `2, 1, 0`) |
| `LEGS_AND_FEET` (`LEFT_LEG, RIGHT_LEG, LEFT_FOOT, RIGHT_FOOT`) | `slowness` | `SharedDebuff(ConstantDebuff)` | `true` | `null` | `healthPercentageLeft = [0.35F, 0.6F, 0.8F]` | `debuffStrength = [3, 2, 1]` (amplifier `2, 1, 0`) |

#### Cơ chế từng loại Debuff

- **`OnHitDebuff`**:
  - Kiểm tra điều kiện sắp xếp config: `damageTaken` phải giảm dần (cao nhất trước), cùng độ dài với `debuffLength`, không rỗng.
  - `handleDamageTaken(damage, healthPerMax, player)`: duyệt toàn bộ map, với mỗi entry có `damage >= key` -> gọi `player.addPotionEffect(new PotionEffect(effect, entry.value, 0, false, false))` và cập nhật `value = Math.max(value, entry.value)`.
  - Nếu `value != -1 && sound != null`: gửi `MessagePlayHurtSound(sound, value)`.
  - `DebuffTimedSound`: `volumeMultiplier = 1.25F`, `debuffDuration = min(300, duration)`, giảm `minusPerTick = (1F / debuffDuration) * 1.25F`, min volume `0.15F`, pitch `1F`, attenuation `NONE`.
- **`ConstantDebuff`**:
  - Kiểm tra điều kiện sắp xếp config: `healthPercentageLeft` phải tăng dần (thấp nhất trước), cùng độ dài với `debuffStrength`, không rỗng.
  - `syncMultiplier(healthPerMax)`: tìm entry đầu tiên có `healthPerMax < key` (strict `<`), đặt `ticks = 0; activeMultiplier = value; break`. Nếu không khớp -> `activeMultiplier = 0`.
  - `update(player, healthPerMax)`:
    - Nếu `!isEnabled` -> return.
    - Nếu `activeMultiplier == 0` -> `ticks = 0`.
    - Ngược lại:
      - Nếu `ticks == 0`: nếu `healthPerMax != -1` gọi `syncMultiplier(healthPerMax)`; nếu `activeMultiplier != 0` gọi `player.addPotionEffect(new PotionEffect(effect, 169, activeMultiplier - 1, false, false))`.
      - `ticks++`; nếu `ticks >= 79` -> `ticks = 0` (tức refresh mỗi 79 ticks với duration 169 ticks).
- **`SharedDebuff`** (tự động bọc khi `slot.playerParts.length > 1`):
  - Cộng dồn `damage += (int) damage; damageCount++` và `healingDone += (int) healingDone; healingCount++` trong suốt tick.
  - `tick(player)`:
    - Tính trung bình tỉ lệ máu các bộ phận thuộc slot: `healthPerMax = (sum(part.currentHealth / part.getMaxHealth())) / parts.length`.
    - Nếu `healingCount > 0`: `healingDone /= healingCount`, gọi `debuff.handleHealing(...)`.
    - Nếu `damageCount > 0`: `damage /= damageCount`, gọi `debuff.handleDamageTaken(...)`.
    - Reset các bộ đếm về `0`.
    - Gọi `debuff.update(player, healthPerMax)`.

---

## 5. Network Packets (`IMessage`), Config, Lệnh, Chest Loot & UI/HUD/Tutorial/Config GUI

### 5.1. Danh sách 8 `IMessage` Packets (Channel `"firstaid"`)

| ID | Class | Hướng (`Side`) | Payload | Hành vi Handler |
| --- | --- | --- | --- | --- |
| `1` | `MessageUpdatePart` | `CLIENT` | `byte id`, `int maxHealth`, `float absorption`, `float currentHealth` (validate `>= 0` & `fromID(id).id == id`) | Cập nhật `maxHealth`, `absorption`, `currentHealth` cho 1 part trên client |
| `2` | `MessageApplyHealingItem` | `SERVER` | `byte part.id`, `boolean isMainHand` | Kiểm tra `getPartHealer(heldItem)`, trừ 1 item (`shrink(1)`), gán `part.activeHealer = healer` |
| `3` | `MessageConfiguration` | `CLIENT` | `NBTTagCompound playerDamageModel`, `boolean syncConfig`, (+ các trường `@ExtraConfig.Sync` nếu `syncConfig`) | Deserialize model, set `tutorialDone` hoặc gửi chat hint tutorial, đặt `HUDHandler.ticker = 200`, `FirstAid.isSynced = true` |
| `4` | `MessageApplyAbsorption` | `CLIENT` | `float amount` | Gọi `damageModel.setAbsorption(amount)` trên client |
| `5` | `MessageAddHealth` | `CLIENT` | `float[8] table` | Gọi `part.heal(table[i], player, false)` cho 8 part (`id = i + 1`) |
| `6` | `MessagePlayHurtSound` | `CLIENT` | `SoundEvent sound`, `int duration` | Gọi `DebuffTimedSound.playHurtSound(sound, duration)` |
| `7` | `MessageClientRequest` | `SERVER` | `byte type.ordinal()` (`0=TUTORIAL_COMPLETE`, `1=REQUEST_REFRESH`) | `TUTORIAL_COMPLETE`: đánh dấu `hasTutorial = true`; `REQUEST_REFRESH`: gửi lại `MessageSyncDamageModel(model, true)` |
| `8` | `MessageSyncDamageModel` | `CLIENT` | `NBTTagCompound playerDamageModel`, `boolean scaleMaxHealth` | Nếu `scaleMaxHealth` gọi `runScaleLogic`, sau đó `deserializeNBT` |

### 5.2. Toàn bộ trường cấu hình trong `FirstAidConfig`

- **Top-level**:
  - `enableSoundSystem = true` (`@Advanced`)
  - `scaleMaxHealth = false` (`@RequiresWorldRestart`, `@Sync`)
  - `capMaxHealth = true` (`@RequiresWorldRestart`, `@Sync`)
  - `watchSetHealth = true` (`@Advanced`)
  - `hardMode = false` (`@RequiresMcRestart`)
  - `vanillaHealthCalculation = AVERAGE_ALL` (`AVERAGE_ALL`, `AVERAGE_CRITICAL`, `MIN_CRITICAL`, `CRITICAL_50_PERCENT_OTHER_50_PERCENT`; `@RequiresWorldRestart`, `@Sync`)
  - `useFriendlyRandomDistribution = false`
  - `debug = false` (`@RequiresMcRestart`, `@Advanced`)
- **`damageSystem`** (`@RequiresWorldRestart`, `@Sync`):
  - `maxHealthHead = 4`, `causeDeathHead = true`, `maxHealthLeftArm = 4`, `maxHealthLeftLeg = 4`, `maxHealthLeftFoot = 4`, `maxHealthBody = 6`, `causeDeathBody = true`, `maxHealthRightArm = 4`, `maxHealthRightLeg = 4`, `maxHealthRightFoot = 4` (all `maxHealth*` range `[2, 12]`)
- **`overlay`**:
  - `vanillaHealthBarMode = HIDE` (`NORMAL`, `HIGHLIGHT_CRITICAL_PATH`, `HIDE`)
  - `displayMode`: `visibleDurationTicks = -1` (range `[-1, 600]`), `flash = true`
  - `overlayMode = PLAYER_MODEL` (`OFF`, `NUMBERS`, `HEARTS`, `PLAYER_MODEL`, `PLAYER_MODEL_4_COLORS`, `PLAYER_MODEL_OLD_COLORS`, `PLAYER_MODEL_OLD_4_COLORS`)
  - `pos = TOP_LEFT` (`TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_RIGHT`, `BOTTOM_LEFT`)
  - `xOffset = 0` (`@Advanced`), `yOffset = 1` (`@Advanced`)
  - `alpha = 50` (range `[0, 200]`, `@Advanced`)
  - `armorTooltipMode = REPLACE` (`REPLACE`, `APPEND`, `NONE`; `@Advanced`)
  - `enableEasterEggs = true` (`@Advanced`)
- **`internalHealing`** (`@RequiresWorldRestart`, `@Sync`):
  - `bandage = Entry(4, 18, 2500)`
  - `plaster = Entry(2, 22, 3000)`
  - Ranges: `totalHeals [1, 127]`, `secondsPerHeal [1, 32767]`, `applyTime [0, 16000]`
- **`externalHealing`** (`@RequiresWorldRestart`, `@Sync`):
  - `allowNaturalRegeneration = false` (`@RequiresWorldRestart`)
  - `allowOtherHealingItems = true`
  - `sleepHealPercentage = 0.07D` (range `[0, 1]`)
  - `otherRegenMultiplier = 0.75D` (range `[0, 20]`, `@Advanced`)
  - `naturalRegenMultiplier = 0.5D` (range `[0, 20]`, `@Advanced`)
  - `resistanceReductionPercentPerLevel = 20` (range `[1, 40]`)
- **`debuffs`** (`@Advanced`):
  - `head`: `blindness = true`, `blindnessConditions([2F, 1F], [160, 80])`, `nausea = true`, `nauseaConditions([3F, 2F], [320, 240])`
  - `body`: `nausea = true`, `nauseaConditions([4F, 2F], [320, 160])`, `weakness = true`, `weaknessConditions([0.25F, 0.50F], [2, 1])`
  - `arms`: `mining_fatigue = true`, `miningFatigueConditions([0.25F, 0.50F, 0.75F], [3, 2, 1])`
  - `legsAndFeet`: `slowness = true`, `slownessConditions([0.35F, 0.6F, 0.8F], [3, 2, 1])`
  - Ranges: `damageTaken [0, 10]`, `debuffLength [0, 32767]`, `healthPercentageLeft [0, 1]`, `debuffStrength [0, 127]`
- **`locationalArmor`** (`@RequiresWorldRestart`, `@Advanced`, `@Sync`):
  - `armor`: `headArmorMultiplier = 6D`, `chestArmorMultiplier = 2.5D`, `legsArmorMultiplier = 3D`, `feetArmorMultiplier = 6D` (range `[1, 16]`); `headArmorOffset = 1D`, `chest/legs/feetArmorOffset = 0D` (range `[0, 4]`)
  - `toughness`: `head = 4D`, `chest = 3D`, `legs = 3D`, `feet = 3.5D` (range `[1, 16]`); all offsets `0D` (range `[0, 4]`)
- **`enchantmentHandling`** (`@RequiresWorldRestart`, `@Advanced`, `@Sync`):
  - `armorEnchantmentMode = LOCAL_ENCHANTMENTS` (`GLOBAL_ENCHANTMENTS`, `LOCAL_ENCHANTMENTS`)
  - `enchantmentMultiplier = 4` (range `[1, 4]`)
  - `overrideEntries` (`@Advanced`): `resourceLocation = ["minecraft:feather_falling"]`, `multiplierOverride = [1]` (range `[1, 4]`)

### 5.3. Lệnh (`DebugDamageCommand`)

- Tên lệnh: `/damagePlayerPart`
- Usage: `/damage [part] [damage] (invoke debuffs)` (chỉ người chơi sử dụng được)
- Tham số:
  - `args[0]`: tên `EnumPlayerPart` (không phân biệt hoa thường) hoặc `"ALL"`.
  - `args[1]`: `float damage`. Nếu `> 0`: gây sát thương qua `DamageDistribution.handleDamageTaken(new DirectDamageDistribution(part, debuff), model, damage, player, DamageSource.OUT_OF_WORLD, false, false)`. Nếu `< 0`: hồi `-damage` qua `part.heal(-damage, player, debuff)`. Nếu `== 0`: bỏ qua.
  - `args[2]` (tùy chọn, mặc định `true`): `boolean debuff`.
- Sau khi thực thi gửi `MessageSyncDamageModel(model, false)`.
- Tab completion: `args.length == 1` -> 8 part + `"ALL"`; `args.length == 3` -> `"true"`, `"false"`.

### 5.4. Chest Loot (`EventHandler.onLootTableLoad`)

| Bảng Loot | Pool | Bandage (weight / count) | Plaster (weight / count) | Morphine (weight / count) |
| --- | --- | --- | --- | --- |
| `CHESTS_SPAWN_BONUS_CHEST` | `"main"` | weight `8`, count `1..3` | weight `16`, count `1..5` | weight `4`, count `1..2` |
| `CHESTS_STRONGHOLD_CORRIDOR`, `CHESTS_STRONGHOLD_CROSSING`, `CHESTS_ABANDONED_MINESHAFT` | `"main"` | weight `20`, count `1..3` | weight `24`, count `1..5` | weight `8`, count `1..2` |

### 5.5. Màn hình UI / HUD / Tutorial / Config GUI

- **Keybinding**: `keybinds.show_wounds`, phím mặc định `Keyboard.KEY_H`, category `"First Aid"`.
  - Khi bấm: nếu `!damageModel.hasTutorial` -> set `hasTutorial = true`, mở `GuiTutorial`; ngược lại mở `GuiHealthScreen(damageModel)`.
- **`GuiHealthScreen`** (`X_SIZE = 256`, `Y_SIZE = 137`, `doesGuiPauseGame() = false`):
  - Texture `firstaid:textures/gui/show_wounds.png`.
  - 8 `GuiHoldButton` (id `1..8`, width `52`, height `20`), trái `x = guiLeft + 4` (HEAD, LEFT_ARM, LEFT_LEG, LEFT_FOOT tại `y = guiTop + 8, 33, 58, 83`), phải `x = guiLeft + 199` (BODY, RIGHT_ARM, RIGHT_LEG, RIGHT_FOOT tại `y = guiTop + 8, 33, 58, 83`).
  - Nút id `9` (`gui.done` / `gui.cancel`), nút id `10` (`"resync"` chỉ hiện khi `showDebugInfo == true`, gửi `REQUEST_REFRESH`).
  - `GuiHoldButton`: giữ chuột trái đủ `holdTime` ms (từ `getPartHealingTime`, ví dụ Bandage `2500` ms, Plaster `3000` ms), hiển thị đếm ngược `0.0` giây bên cạnh nút, khi đủ thời gian gửi `MessageApplyHealingItem(playerPart, activeHand)`.
  - Hiển thị mô hình người chơi (`GuiInventory.drawEntityOnScreen`), số thời gian Morphine còn lại (`gui.morphine_left`), gợi ý áp dụng (`gui.apply_hint`), biểu tượng giường + tooltip `sleepHealPercentage`, tooltip active healer + thời gian tới lần hồi tiếp theo.
- **`HUDHandler` & `PlayerModelRenderer` & `HealthRenderUtils`**:
  - `FADE_TIME = 30` ticks.
  - 7 `OverlayMode`: `OFF`, `NUMBERS`, `HEARTS`, `PLAYER_MODEL`, `PLAYER_MODEL_4_COLORS`, `PLAYER_MODEL_OLD_COLORS`, `PLAYER_MODEL_OLD_4_COLORS`.
  - 4 vị trí (`TOP_LEFT`, `TOP_RIGHT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT`), ẩn ở `BOTTOM_LEFT` khi mở `GuiChat`, ẩn ở `TOP_LEFT` khi bật F3 (`showDebugInfo`).
  - `PlayerModelRenderer.getState(part, fourColors)`:
    - `currentHealth <= 0.001F` -> `5`
    - `abs(currentHealth - maxHealth) < 0.001F` -> `0`
    - `!fourColors && pct > 0.75F` -> `1`
    - `pct > 0.5F` -> `2`
    - `!fourColors && pct > 0.25F` -> `3`
    - else -> `4`
  - `FlashStateManager`: mỗi bước `150` ms, chạy đến state `8` thì dừng (`currentState = 0`), flash khi `currentState % 2 == 0`.
  - `HealthRenderUtils.drawAsString`: chuyển sang dạng text `0.0/max` khi `(maxHearts + extraHearts > 8 && allowSecondLine) || (maxHearts + extraHearts > 12)`.
- **`FirstaidIngameGui`**:
  - Khi `vanillaHealthBarMode == HIDE`: hủy `ElementType.HEALTH`.
  - Khi `vanillaHealthBarMode == HIGHLIGHT_CRITICAL_PATH && vanillaHealthCalculation == AVERAGE_ALL`: hủy `ElementType.HEALTH` và tự vẽ thanh tim vanilla, tô kiểu hardcore (`y = 45`) cho số nửa tim tương ứng bộ phận critical thấp máu nhất (`ceil((minCriticalHealth / currentMaxHealth) * player.getMaxHealth())`).
- **`GuiTutorial`**:
  - Dùng `demoModel = PlayerDamageModel.create()` làm nền `GuiHealthScreen`, thanh hướng dẫn phía trên (`guiTop = parent.guiTop - 30`), nút `>` (id `0`) để đi qua các bước: `welcome`, `line1`, `line2`, damage `LEFT_FOOT` `4F`, `line3`, `applyMorphine()`, `line4`, `line5`, heal `LEFT_FOOT` `3F`, `sleephint` (nếu `sleepHealPercentage != 0`), `line6`, damage `HEAD` `16F`, `line7`, `line8`, `end`. Kết thúc hoặc bấm Done gửi `MessageClientRequest(TUTORIAL_COMPLETE)`.
- **`GuiFactory` & `GuiConfigScreen`**:
  - Cung cấp Config GUI qua Forge `IModGuiFactory`, có nút `Show more` / `Show less` (id `1999`) để ẩn/hiện các tùy chọn `@ExtraConfig.Advanced`.
