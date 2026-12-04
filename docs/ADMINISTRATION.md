# MineNight administration guide

MineNight Practice core for Paper 1.21.11. Build using JDK 25 and Maven (`build.bat` on Windows, `build.sh` on Linux/macOS, or GitHub Actions). Grim and TotemGuard remain separate plugins.

## Players

| Feature | Commands |
| --- | --- |
| Practice | `/rtp [plains|snow|desert|mushroom|badlands]`, `/rtpgui`, `/rtpq`, `/spawn`, `/back` |
| Kits | `/kit [1-9]`, `/k1`–`/k9`, `/copykit <player> <1-9>`, `/kitroom`, `/regear` (`/rg`) |
| Tier tests | `/tiertest [check|accept|decline|leave|icons|pause|resume|rerun]` |
| Teleports | `/tpa`, `/tpahere`, `/tpaccept`, `/tpadecline` |
| Preferences | `/settings`: chat, TPA, TPAHere, auto accept, server address, rekit on respawn, personal world time |
| Community | `/discord`, `/website`, `/vote`, `/media` |

Bot, Drain and other commands from external plugins are outside this repository.

## Staff and administration

| Feature | Commands |
| --- | --- |
| Moderation | `/ban <player> <reason_key> [duration]`, `/unban <player> <reason>`, `/mute`, `/unmute`, `/banlist`, `/altlookup`, `/sus`, `/staffmode`, `/screenshare`, `/vanish` |
| Groups and ranks | `/mnperms` (see [Tebex delivery](../TEBEX.md)) |
| Tab and MOTD | `/mntab reload` |
| Performance | `/mnperf`, `/mnperf reload`, `/mnperf mobs <on|off|status>`, `/mnperf drops <on|off|status>`, `/mnperf optimizer [reload]` |
| Spawn | `/prac spawn set here`, `/mnschematic` (requires WorldEdit or FAWE) |
| Kits | `/staffkitroom`, `/below ht3 kit create`, `/above ht3 kit create` |
| Other | `/rtpreload`, `/announcement <message>`, `/mnrestart` |

The existing permission nodes are retained for surviving functionality. Performance administration remains OP-only except the optimizer route, which also supports its existing administrator permission. Keep moderation integrations on the MineNight ban command rather than vanilla pardon.

## Upgrade checklist

1. Back up the server JAR, world files, plugins and configs. Stop the server, replace the JAR and restart fully.
2. Replace old commands in FancyNPC actions, command blocks, server aliases, scripts, documentation, and any external plugin or web integration. Inspect live configurations before deploying; they are not in this repository.
3. Verify the existing biome NPCs point at `rtp plains`, `rtp desert`, `rtp mushroom`, `rtp snow`, `rtp badlands`; the 1v1 NPC uses `rtpq`, Settings uses `settings`, and community NPCs use their corresponding commands.
4. Test permissions as an ordinary player, staff member, administrator and console. Test Tebex commands from console and the AntiCheat bridge. Do not remove existing player data.

| Old command | Replacement |
| --- | --- |
| `/kit1`–`/kit9` | `/k1`–`/k9` |
| `/copy kit <player> <number>` | `/copykit <player> <number>` |
| `/no block drop`, `/noblockdrops` | `/mnperf drops` |
| `/nomobs` | `/mnperf mobs` |
| `/mnban` | `/ban` |
| `/pardon` | `/unban <player> <reason>` |
| `/minenightperms` | `/mnperms` |
| `/minenighttab` | `/mntab` |
| `/sfmode` | `/staffmode` |
| `/tpauto`, `/ip` | `/settings` |
| `/void` | `/spawn` (void world generator and loading retained) |
| `/playeroptimizer [reload]` | `/mnperf optimizer [reload]` |
| `/rerun this round` | `/tiertest rerun` |
| `/votetotal` | Vote counts remain stored for future website integration |
| `/rtp end` | Five remaining practice biomes |

## Config and data

All module files are under `plugins/MineNightAllInOne/`. Existing files are not replaced wholesale.

- Entity cleanup is part of `performance/config.yml` under `entity-cleanup`. Existing explicitly saved values from `entitycleanup/config.yml` are copied on first startup unless the new keys were explicitly configured. The legacy file is left intact for rollback. Cleanup still only tracks reliably player-attributed entities, without forced chunk loading.
- The original TPA auto-accept list and hidden IP-display player list remain in their original files. The settings GUI reads and updates these stores. Rekit and personal time (SERVER, DAY, SUNSET, NIGHT, SUNRISE) are saved in the existing settings/players.yml. The last used kit owner and slot are saved in kits/players.yml; players without a recorded kit need to load or save one first. Tier-test kit editing does not replace the ordinary active kit.
- The five RTP destinations are retained. The obsolete End destination is removed from RTP and RTPQueue config; no world files are deleted.
- Vote totals and announcements still use `votes.yml`. A website integration must read the totals via an authorized server-side integration, not expose arbitrary server files.
- The void generator and configured void world loading remain available even without the teleport command.
- The experimental headless-tab pack is no longer built or shipped. If installed separately, remove it from the client or server pack configuration.
- Normal deaths use vanilla inventory drops, with initial horizontal velocity reduced by 25% and immediate totem drops. Automatic respawn after 2 ticks and silent automatic loading of the last used kit (enabled by default in /settings) are built-in practice behavior, without death-specific settings. Manual kit loads still use their configured sound. Tier-test inventory recovery, scoring, regear rules and block-drop exemptions remain in place. The obsolete death configuration section and tier-test winner sound setting are removed on startup.

## Additional documentation

- [Tebex delivery](../TEBEX.md)
- [TotemGuard integration](../TOTEMGUARD-BANS.md)
- [Historical notes](HISTORY.md) — archived previous guides and release notes, not current configuration instructions.
