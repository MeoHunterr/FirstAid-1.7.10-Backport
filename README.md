# FirstAid (1.7.10 Backport)

> **Disclaimer:** This is an **unofficial backport** of [ichttt/FirstAid](https://github.com/ichttt/FirstAid) (the `1.11.2` branch, updated with `1.12.2` parity features) to **Minecraft Forge 1.7.10**.<br>
> Please **do not** report bugs or issues from this backport to the original author `ichttt`.

---

## Features & Compatibility

- **8-part localized health system:** Splits player health across Head, Body, Left/Right Arms, Left/Right Legs, and Left/Right Feet instead of a single vanilla health bar.
- **Localized armor & damage routing:** Armor pieces protect only the corresponding body parts they cover, with damage routed by hit context and source.
- **Part-based debuffs:** Injuries to specific limbs trigger gameplay penalties (such as slowness, blindness, nausea, weakness, or mining fatigue) according to severity.
- **Healing items:** Includes **Bandage**, **Plaster**, and **Morphine** (suppressing injury debuffs temporarily), plus loot table integration.
- **Debug command:** Retains the standard `/damagePlayerPart` command for testing and administration.
- **Multiplayer ready:** Supports both **Client** and **Dedicated Server** environments with server-to-client synchronization.
- **Mod compatibility:** Built to stay compatible with **Angelica** and **EnviroMine**.

---

## Build Instructions

This project uses RetroFuturaGradle and targets **Java 8 / Minecraft 1.7.10**.

```bash
# Build the mod JAR (includes checks and tests)
./gradlew build

# Build a clean release version
VERSION=1.1.1 ./gradlew clean test build
```

The compiled mod JAR is output to `build/libs/` (e.g. `build/libs/firstaid-1.1.1.jar`).

---

## License & Credits

- **License:** Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see the [LICENSE](LICENSE) file for details.
- **Original Author:** Backported from [FirstAid](https://github.com/ichttt/FirstAid) by **ichttt** (and **TechnikforLife**).
- **1.7.10 Backport:** **meohunterr**
- **Audio Attribution:** `heartbeat.ogg` is used under **CC Attribution 3.0**, sourced from [Human Heartbeat on SoundBible](http://soundbible.com/2162-Human-Heartbeat.html).
