<div align="center">
  <a href="https://minenight.de"><img src="https://mcgamelist.com/icon/minenight.webp" alt="MineNight server icon" width="96" height="96"></a>
  <h1>MineNight</h1>
  <p><strong>Crystal PvP Practice · Minecraft Java Edition</strong></p>
  <p>Practice. Improve. Compete.</p>
  <p><a href="https://minenight.de">Website</a> &nbsp;·&nbsp; <a href="https://discord.gg/mXjqNYF4b6">Discord</a> &nbsp;·&nbsp; <a href="https://modrinth.com/user/7ltq.">Modrinth</a></p>
  <p><code>minenight.de</code> &nbsp;|&nbsp; Minecraft 1.21.11</p>
  <a href="https://github.com/7ltq/minenight/actions/workflows/build.yml"><img alt="Build status" src="https://github.com/7ltq/minenight/actions/workflows/build.yml/badge.svg?branch=main"></a>
</div>

---

## About

MineNight is a Minecraft Java practice server focused on competitive Crystal and Anchor PvP. This repository contains **MineNightAllInOne**, the modular Paper plugin that powers its gameplay, administration and server-side systems.

The project prioritizes responsive gameplay, a consistent interface and maintainable server infrastructure.

## Features

| System | Overview |
| :--- | :--- |
| Practice | Random teleportation across dedicated biome worlds and 1v1 matchmaking |
| Kits | Nine customizable loadouts, personal kit storage, shared kitroom and regear |
| Player experience | Teleport requests, preferences, spawn management and community links |
| Moderation | Centralized sanctions, staff tools, suspicious-activity review and vanish |
| Server presentation | Custom ranks, nametags, tab list, MOTD and messages |
| Performance | Item lifecycle management, entity cleanup, view-distance optimization and inventory synchronization |

Tier tests, round recovery and the command consolidation are available in the [development branch](https://github.com/7ltq/minenight/tree/feature/tier-test-system). Features in development are not necessarily included in the default branch or deployed server. Practice bots and other independently maintained plugins are separate from this core.

## Project structure

| Repository | Purpose |
| :--- | :--- |
| [MineNight](https://github.com/7ltq/minenight) | Gameplay, server core and administration |
| [MineNight AntiCheat](https://github.com/7ltq/minenight-ac) | Separate Grim and TotemGuard integration |

## Development

| Requirement | Target |
| :--- | :--- |
| Server | Paper 1.21.11 |
| Build JDK | Java 25 |
| Build system | Maven |

Build the core locally:

```bash
mvn clean package
```

The compiled plugin is located at `target/MineNightAllInOne.jar`. Builds are also available through [GitHub Actions](https://github.com/7ltq/minenight/actions). Optional integrations include WorldEdit or FAWE, Simple Voice Chat, Vault and Votifier.

## Documentation

- [Commands, configuration and upgrade guide](https://github.com/7ltq/minenight/blob/feature/tier-test-system/docs/ADMINISTRATION.md)
- [Tebex rank integration](https://github.com/7ltq/minenight/blob/feature/tier-test-system/TEBEX.md)
- [AntiCheat integration](https://github.com/7ltq/minenight-ac)
- [Development branch](https://github.com/7ltq/minenight/tree/feature/tier-test-system)

## Maintainer

Developed by **[7ltq](https://github.com/7ltq)**.

Discover Minecraft mods and resource packs on [Modrinth](https://modrinth.com/user/7ltq.).

---

<div align="center">
  <sub>MineNight · Minecraft Java Practice Server · <a href="https://minenight.de">minenight.de</a></sub>
</div>
