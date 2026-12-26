# VoidReaver: The Last Executioner

One boss for Minecraft **1.21.11** on **NeoForge 21.11.42+**. Requires **GeckoLib 5.4.5+** (NeoForge 1.21.11 build), on both client and server.

Every push is compiled and tested by GitHub Actions: a bot plays all attacks and a full fight on a dedicated server, then two real game clients join, watch every phase, and one is kicked and rejoins mid-fight. Results and screenshots land on the `ci-results` branch.

## Install
1. Install NeoForge 21.11.48 (or newer 21.11.x) for Minecraft 1.21.11, with Java 21.
2. Put `voidreaver-neoforge-1.21.11-1.2.0.jar` and `geckolib-neoforge-1.21.11-5.4.7.jar` (5.4.5 or newer 5.4.x) in `mods`. On a server, do the same there.

## Use
- Craft a **Death Warrant**: 7 Echo Shards, 1 Nether Star, 1 Heavy Core (`EEE / ENE / EHE`). Use it on open ground. **Sneak + use** for Nightmare, which also drops **Deicide**.
- Deicide: right-click Shadow Step, sneak + right-click Final Verdict (5 souls), **R** Awakening (20 charged hits, 10 min cooldown). While awakened: swing = golden slash, right-click = Judgement, sneak + right-click = Finisher.
- Commands (operators): `/executioner spawn [nightmare]`, `/executioner phase <1-4>`, `/executioner reset`.
- Settings: `config/voidreaver-common.toml` (health, damage, speed, damage cap, arena size, block breaking) and `config/voidreaver-client.toml` (screen shake, music volume), or Mods > VoidReaver > Config.

## Source
- `src/main/java/.../combat`: attack table, hit shapes, damage maths. No Minecraft code. `tools/sim/run.sh` tests that every attack can be dodged.
- `blockbench/`: editable models (Blockbench with the GeckoLib plugin).
- `src/selftest`: the automated tests. Not part of the released jar.
- `tools/art`, `tools/audio`: generators for every texture, animation and sound.
