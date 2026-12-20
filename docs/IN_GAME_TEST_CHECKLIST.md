# In-Game Test Checklist (Minecraft 1.7.10 — Client + Dedicated Server)

**Artifact:** `build/libs/firstaid-1.0.0.jar`  
**Recommended test setup:** Forge 1.7.10 (10.13.4.1614) Client + Dedicated Server, with **Angelica** (client) and **EnviroMine** (both sides) installed.

---

## 1. Dedicated Server Boot & Config
- [ ] Copy `firstaid-1.0.0.jar` to Dedicated Server `mods/` and start server — boots cleanly with zero `NoClassDefFoundError` or client-class crashes.
- [ ] Open `config/firstaid.cfg`: verify `enableLowHealthHeartbeat=false`, debuff condition arrays (`damageTaken`, `debuffLength`, `healthPercentageLeft`, `debuffStrength`) are generated cleanly.
- [ ] Toggle `allowNaturalRegeneration=true`, restart server, check `/gamerule naturalRegeneration` returns `true`; toggle back to `false` and verify it returns `false`.
- [ ] Join Dedicated Server from Client: HUD displays server-synced 8-part HP immediately on login (no stuck temp model, no vanilla health bar unless enabled in config).

## 2. Crafting & Healing Items (Bug #1, #2, #13)
- [ ] **Bandage recipe:** Craft with 4× vanilla String + 3× Wool (test mixed wool colors, e.g. white + red) in `S S / WWW / S S` pattern → produces **Bandage**.
- [ ] **Plaster recipe:** Craft with 2× vanilla String + 2× Wool in `SS / WW` pattern → produces **Plaster**.
- [ ] **Morphine recipe:** Craft with Glass Bottle + 2× Fermented Spider Eye → produces **Morphine**.
- [ ] **Last Bandage / Plaster survival (CRITICAL):**
  1. Damage `HEAD` via `/damagePlayerPart HEAD 2` (or mob hit).
  2. Hold **exactly 1** Bandage (`stackSize == 1`), right-click, hold to apply on `HEAD`.
  3. Confirm held stack disappears, `HEAD` shows active healing icon in `H` GUI, and **continues healing all 4 ticks (+4 HP)** without disappearing.
  4. Repeat with **exactly 1** Plaster, then **relocate / relog or change dimension** mid-heal — confirm active healer survives reload!
- [ ] **Morphine animation & suppression:** Eat Morphine (eating animation + sound), confirm debuffs (Weakness/Slowness/Mining Fatigue/Blindness) are suppressed for 3:30–4:30, then resume after timer reaches `00:00`.

## 3. Debug Command & Lethality (`/damagePlayerPart`)
- [ ] Run `/damagePlayerPart` with Tab-completion: arg 1 suggests all 8 parts (`HEAD`, `BODY`, `LEFT_ARM`, ...), arg 3 suggests `true`/`false`.
- [ ] Run `/damagePlayerPart HEAD 2 true`: `HEAD` drops by 2 HP, triggers **Blindness (8s)** + **heartbeat sound**, and **Nausea (12s)**.
- [ ] Run `/damagePlayerPart LEFT_FOOT 4` and `/damagePlayerPart RIGHT_FOOT 4`: both feet reach 0 HP, player stays **alive**, receives **Slowness**.
- [ ] Run `/damagePlayerPart HEAD 4`: player dies immediately with generic death message; on respawn, all 8 parts reset to full HP and active healers/morphine are cleared.

## 4. Damage Sources, Void, Drowning & Armor (Bug #3, #4, #5, #7)
- [ ] **Drowning / Suffocation:** Stay underwater until drowning ticks start — damage spreads across limbs (`ANY_NOKILL`) and does **not** instant-kill in 2 ticks while limbs still have HP.
- [ ] **Void vs `/kill`:** Fall into the Void (or take normal `outOfWorld` damage) — loses 4 HP per tick gradually instead of 1-shotting all 8 parts; `/kill` zeroes all 8 parts and kills instantly.
- [ ] **Local Armor & Durability:** Equip Iron/Diamond armor and take melee hits — hit armor piece reduces local damage and loses durability proportional to incoming damage (not 4× slower).
- [ ] **Absorption & Dimension Change:** Eat an Enchanted/Golden Apple, take partial damage on one part so absorption decreases cleanly (no infinite refill), then enter a **Nether Portal** — confirm remaining HP and absorption survive the dimension change intact on tick 1.

## 5. Mod Compatibility (`Angelica` & `EnviroMine`)
- [ ] **Angelica HUD rendering:** Open `H` (`Show Wounds`), toggle F3 debug screen, open chat, test HUD in all 4 corners (`position = 0..3`) and numeric mode (`displayHealthAsNumber = true`) — zero lighting/tint bleed, zero missing textures or corrupted hotbar icons.
- [ ] **EnviroMine survival sources:** Trigger thirst/dehydration or hypothermia/heatstroke — damage routes cleanly to `BODY` / `HEAD` with zero NPEs in server console.
- [ ] **Chest Loot:** Create a new world with **Bonus Chest** enabled (or inspect Mineshaft/Stronghold chests) — confirm Bandages, Plasters, and Morphine can generate as chest loot.
