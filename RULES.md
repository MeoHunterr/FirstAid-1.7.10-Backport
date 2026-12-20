# RULES.md

Technical standards and constraints for backporting FirstAid to Minecraft 1.7.10 (Forge / RetroFuturaGradle).

## 1. Dedicated Server Safety (Invariant)
- **Zero client imports on server/common code:** Strictly forbid importing or referencing `net.minecraft.client.*`, `org.lwjgl.*`, `GuiScreen`, `KeyBinding`, or `Minecraft.getMinecraft()` in any class loaded on a Dedicated Server.
- **Strict isolation:** Place all client-only behavior inside `ClientProxy` (or client-only classes invoked exclusively through `ClientProxy`) and annotate client-only overrides/handlers with `@SideOnly(Side.CLIENT)` where required by Forge. Never rely on runtime `isRemote` checks to guard direct references to client-only classes.

## 2. Mandatory API Mapping (1.11.2 → 1.7.10)

| Minecraft 1.11.2 API | Minecraft 1.7.10 Equivalent |
| --- | --- |
| `Capabilities` (`ICapabilityProvider`, `CapabilityManager`) | `IExtendedEntityProperties` + NBT persistence + `PlayerEvent.Clone` (preserve data on respawn/dimension change) |
| `EntityEquipmentSlot` | Armor slot index: `0 = boots`, `1 = leggings`, `2 = chestplate`, `3 = helmet` via `player.getCurrentArmor(int)` |
| `ItemStack.EMPTY` / `stack.isEmpty()` | Safe `null` checks (`stack == null` / `stack != null && stack.stackSize > 0`) |
| `EnumHand` / `player.getHeldItem(hand)` | `player.getCurrentEquippedItem()` |
| `SoundEvents` | Resource string (e.g., `"firstaid:..."`) backed by `assets/<modid>/sounds.json` |
| `@Config` annotation | Forge 1.7.10 `Configuration` (`net.minecraftforge.common.config.Configuration`) |
| Networking | `SimpleNetworkWrapper` (`IMessage` + `IMessageHandler`) |

## 3. Mod Compatibility Rules
- **Custom Damage Sources (`EnviroMine`, `Lycanites Mobs`, `Glenn's Gases`, etc.):** Always null-check `DamageSource` and `source.damageType` before inspecting or dispatching damage. Handle unknown or custom `damageType` values gracefully with a safe fallback so third-party damage never causes NPEs or crashes.
- **HUD Rendering & OpenGL State (`Angelica`):** When rendering overlays in `RenderGameOverlayEvent`, always restore OpenGL state cleanly after drawing—explicitly reset color (`GL11.glColor4f(1F, 1F, 1F, 1F)`) as well as blend and lighting states—to prevent visual glitches or conflicts with Angelica.

## 4. Code Style & Verification
- **Strict Java 8 compliance:** Do not use Java 9+ syntax or APIs (e.g., `var`, `List.of()`, `Map.of()`, switch expressions, text blocks, records).
- **No placeholder code:** Do not leave fake `TODO`s, empty stubs, or redundant comments that merely narrate obvious code.
- **Checkstyle compliance:** If `checkstyleMain` reports any formatting or style errors, fix all of them cleanly before concluding the task.
