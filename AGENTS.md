# AGENTS.md

## Project Overview
Backport the **FirstAid** mod from Minecraft 1.11.2 (`ref/FirstAid-1.11.2`) to Minecraft 1.7.10 (Forge / RetroFuturaGradle). The port must target Java 8 and remain compatible with Dedicated Servers, Angelica, and EnviroMine.

## Environment & Build Commands
All build and verification commands MUST run inside the `mc-dev` distrobox container:

```bash
distrobox enter mc-dev -- bash -lc "cd /home/meohunter/Documents/firstaid1.7.10 && ./gradlew build"
```

- **JDK Daemon vs. Target Runtime:** Gradle runs on the **Temurin 25** daemon JDK, while compilation and runtime target **Java 8 / Minecraft 1.7.10**.

## Workspace Boundaries
- `ref/FirstAid-1.11.2/` is **READ-ONLY** reference source for comparing original 1.11.2 logic. NEVER modify, delete, or run builds inside it.
- Primary mod implementation lives under `src/main/`.

## Workflow & Discipline
- **Phase-by-phase execution:** Work strictly on the current phase requested by the user. Do not merge phases or refactor outside the active scope.
- **Mandatory build gate:** Every code change MUST pass `./gradlew build` (including `checkstyleMain` if enabled) before reporting completion.
- **Git discipline:** NEVER run `git commit` or `git push` unless explicitly instructed by the user.
- **Clarify ambiguity:** If a design, gameplay, or balance decision is ambiguous, ask the user briefly instead of guessing.

## References
- [RULES.md](./RULES.md) — Mandatory 1.7.10 technical standards, Dedicated Server safety, 1.11.2 → 1.7.10 API mapping, mod compatibility, and code style.
- [PORT_PLAN.md](./PORT_PLAN.md) — Phased porting plan and architecture *(to be created in Phase 1)*.
