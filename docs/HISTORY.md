# Historical notes

This archive preserves the previous release notes and guides for reference. Commands, settings and implementation details here can be obsolete. Follow the root README for the current release.

## ALTLOOKUP.txt

MineNight All-in-One 1.6.3 - IP-based Alt Lookup

/altlookup <player> - staff only

Configuration: plugins/MineNightAllInOne/moderation/config.yml
  ip-detection:
    enabled: true
    auto-ban-matching-ips: true
    exempt-uuids: []

If an incoming player matches the last recorded IP hash of a player with an active ban,
the incoming account inherits the same ban deadline (including permanent bans).
The inherited ban is cleared when its source ban is manually removed or expires.

NOTE: Shared IP does not prove account ownership. Siblings, schools, VPNs and
shared networks may share IP addresses. Review /altlookup results before
assuming two names belong to one player.

Build by running build.bat in the MineNightAllInOne folder.

---

## ANTI_GHOST_TOTEM.txt

MineNight Anti-Ghost Totem Sync (Paper 1.21.11)

New module: totemsync
Config: plugins/MineNightAllInOne/totemsync/config.yml
Default: enabled: true

The module coalesces server-authoritative inventory resyncs on totem-related inventory clicks, drags, hotbar/offhand swaps and successful totem pops. It does not grant, replace, consume or move items and does not cancel damage, inventory clicks, or resurrection.

This reduces persistent client/server inventory display desync after totem operations. No server-only plugin can guarantee that a client will never briefly display a ghost item when network packets are delayed. No false totem protection is granted.

If another plugin alters these inventory actions, verify compatibility on a test server. Use enabled: false to disable.

---

## CHANGES.txt

MineNight All-in-One 1.5.2
- Defaults to disabled block drops, and suppresses block item spawns immediately after break/explosion events.
- New optional built-in basic AutoTotem pattern monitor. Not the full TotemGuard plugin and no packet-level detection. Alerts only; no bans.
- Config: plugins/MineNightAllInOne/performance/config.yml (block-drops.disabled: true)
- Config: plugins/MineNightAllInOne/totemmonitor/config.yml
- Hotbar IP: plugins/MineNightAllInOne/tab/config.yml -> actionbar.text
- If a saved config still has disabled: false, set it to true or run /noblockdrops on.
- Falling blocks, custom plugin item spawns, player inventory drops are not universally suppressed.
- Test on a backup server.


1.6.2
- Regear shulker is single-use and disappears after opening.
- /kit GUI redesigned closer to the requested chest/ender-eye layout.
- Kitrooms now have 3 pages per kit.

1.6.3
- /altlookup <player> lists accounts sharing the last recorded IP fingerprint.
- On login, an alt matching an actively banned account inherits the same ban expiry.
- When the source account is unbanned, inherited sanctions are cleared.
- Settings: moderation/config.yml -> ip-detection.enabled, ip-detection.auto-ban-matching-ips, ip-detection.exempt-uuids.

1.6.6
- Added configurable sound when a saved kit is loaded.
- Schematic module is loaded only if WorldEdit or FAWE is available.
- Avoids disabling modules that were not successfully enabled.

1.6.7
- Renamed custom /schematic commands to /mnschematic to avoid the WorldEdit /schematic collision.
- Tab completion for /mnschematic remains enabled (load, paste, list, staff mode, protect and schematic files).

1.6.8
- Kit chest right-click opens read-only saved loadout preview, with Save Inventory to Kit action.
- Kit ender-eye opens personal per-kit 27-slot enderchest, persists independently per player.
- /kitroom is now a single shared 3-page item selection for all players.
- /staffkitroom edits shared templates for all players, with per-page persistence.
- First legacy kitroom pages migrated to shared pages if available.

1.6.9
- No player combat in protected schematic regions.
- Block /bot commands inside protected schematic regions.
- Show public permission-default commands such as /kit, /rtp, /settings correctly in client suggestions.

1.7.0
- Restores gradient nametags with one-time migration.
- Uses Paper native command visibility and permission checks for ordinary commands.

1.7.2
- Added public /discord and /website clickable link commands.
- /rtp defaults to Plains and accepts plains, snow, desert, mushroom, badlands.
- /rtp tab completion for supported biomes.

1.7.3
- Protected schematic areas still prevent walking out, but allow command/plugin teleports out.
- Avoid treating PlayerTeleportEvent as walking movement.
- Ender pearl teleports remain blocked from protected areas.

1.7.4
- Loading saved kits restores max health, 20 hunger and 20 saturation. Potion effects are preserved.

1.7.5
- Staff /vanish hides staff members from normal players, including tab visibility.
- /totemcheck <player> safely simulates an offhand totem pop (consumes one totem but causes no damage) and measures re-equip ticks; staff-only, cooldown and timeout.
- The TotemMonitor per-tick loop now only checks players with an active recorded pop rather than scanning all online players.
- No claims of built-in client-side Crystal/Anchor/Food/Crossbow/Pearl optimizers: these require client prediction and cannot be replicated as a vanilla Paper plugin.

v1.7.6
- Join teleport to the configured practice spawn is silent; /spawn still shows its confirmation.
- Entity cleanup on successful teleport, disconnect and respawn for tracked player-owned
  placed entities (including crystals), launched projectiles (including pearls) and
  manually dropped items. Does not remove other players' entities or scan entire worlds.
- Unattributed XP orbs are not deleted: Minecraft/Paper does not reliably expose an owner
  for all XP orbs, and deleting nearby orbs could steal other players' XP.
- Default item despawn changed to 10 seconds (200 server ticks). Existing config values
  of 15 seconds are upgraded to 10; custom non-15 values are retained.
- Bounded owner entity IDs; pruning only runs while entities are tracked.


MineNight All-in-One 1.7.7
- Fixed schematic spawn protection trapping players inside the protected region.
- Removed the movement-lock handler: players can now walk out of spawn normally.
- /tpa and /tpahere teleports remain allowed; the target can leave the protected region on foot.
- Block/place, interaction, projectile and combat protection inside the schematic region remains active.


MineNight All-in-One 1.7.8
- Added a horizontal spawn-border rule based on the protected schematic footprint.
- Players can move freely inside spawn; touching the outermost border blocks or crossing outside returns them to the configured practice spawn.
- /tpa and /tpahere arrivals are still allowed; players are returned when they touch the border or try to walk out.
- Border detection is event-driven and only checks block-coordinate changes; no repeating task or world/entity scan.
- Staff with schematic admin permission and Schematic Staff Mode are exempt.


MineNight All-in-One 1.7.9
- Fixed spawn-border handling so intentional teleports (join spawn, /spawn, /tpa and /tpahere) are not treated as walking through the border.
- Prevented the border return task from cancelling its own return-to-spawn teleport.
- Join teleport now always runs, even when an older config has teleport-on-join disabled.
- Added explicit console diagnostics when the configured spawn world is unavailable or a spawn teleport fails.
- XP clumping is configured in Paper/Spigot server configuration, not through a MineNight command; see PAPER_XP_CLUMPING.txt.


MineNight All-in-One v1.8.1
- Reorganized MineNightPerms color selection into separate Gradients and Solid Colors categories.
- Both Role Color and Name Color use the same complete preset catalog.
- Added Owner Cyan, SR Admin Red, SR Admin Name Gold, Napooo Aqua, Dev Admin Purple and SR Mod Green presets based on the supplied screenshots.
- Color selections continue to apply independently to the role prefix and player name in chat and nametags.


MineNight All-in-One v1.8.2
- Added a built-in Media role if it does not already exist in the saved MineNightPerms configuration.
- Media prefix uses a pink video-camera symbol followed by a cyan plus; player names use the matching pink.
- Media role is available in the group editor and player role assignment GUI.
- Added Media Pink and Media Cyan presets to the Solid Colors picker.
- Existing Media role settings are preserved on reload and restart.


MineNight All-in-One v1.8.3
- Changed the Media prefix from the video-camera glyph to the still-camera glyph (📷), matching the supplied reference.
- The Media nametag now displays only the pink camera, cyan plus, and pink player name; it does not display the word MEDIA.
- Added startup migration for existing Media groups with a blank/legacy prefix and default white colors, so existing servers receive the corrected display without manually recreating the role.
- Existing non-default administrator color choices are preserved.


MineNight All-in-One v1.8.4
- Replaced the unsupported emoji camera with Minecraft Java's built-in camera glyph U+E10D.
- Removed the extra space between the camera and cyan plus; the normal small gap before the player name remains.
- Existing Media groups are migrated automatically to the corrected compact prefix on startup.
- Camera and plus now share the same native Minecraft font metrics and baseline.


MineNight All-in-One 1.8.4
- Media nametag now uses the exact requested video-camera emoji (📹), not the
  previous private-use camera glyph.
- Camera is pink (#E52DBB), plus is cyan (#00C8F0), and player name is pink.
- Camera and plus are a compact single prefix with no gap between symbols; the
  name follows after one normal space.
- Legacy Media emoji field is cleared on startup to prevent duplicate symbols.


MineNight All-in-One v1.8.5
- Removed the separator after the Media plus sign: its nametag is now exactly 📹+PlayerName, with no spaces between any of the three parts.
- Other roles keep their normal single space before player names.
- Applied consistently to the custom TextDisplay nametag and the vanilla scoreboard fallback.


MineNight All-in-One v1.8.6
- Media nametag plus is now rendered as a literal standalone ASCII "+" Adventure component.
- The plus uses the default Minecraft font and cyan color #00C8F0.
- No custom glyph, scale, bold, italic, or MiniMessage formatting is applied to the plus.
- Camera remains the exact 📹 emoji in pink; player name remains pink.
- Camera, plus, and player name remain adjacent with no inserted spaces.
- Applied to both the TextDisplay nametag and vanilla scoreboard fallback.


MineNight All-in-One v1.8.7
- Media tablist now uses the exact same compact camera + name components as the in-world nametag, with no spaces and a normal-width cyan plus.
- Vanish now enables flight and restores the player's previous flight settings when disabled.
- Vanished players are hidden from every non-operator; server operators can still see them.
- Newly joining non-operators also cannot see already-vanished players.


MineNight All-in-One v1.8.7
- Media tablist now uses the same compact camera + cyan plus + pink name components as the in-world nametag, with no spaces.
- Vanish enables flight while active and restores the player's previous flight state when disabled or when the plugin shuts down.
- Vanished players are hidden from all non-operators; only server operators can see them, including players who join while vanish is active.
- Quit announcements are suppressed when a vanished player disconnects.
- Passenger nametag displays are hidden/suspended during vanish so floating labels cannot reveal the vanished player.


MineNight All-in-One v1.8.8
- Fixed the shared /kitroom inventory so players can freely move and rearrange items in their own inventory while the kitroom is open.
- Shared kitroom template slots remain read-only and continue granting copies of the selected stack.
- Shift-click and collect-to-cursor transfers are blocked from moving shared template items or inserting player items into the template.
- Dragging within the player's own inventory remains allowed; drags touching the shared template inventory remain blocked.


1.8.9
- Existing default RTP/RTPQueue world names are migrated from world_plain/world_snow/etc. to MineNightBiomeGen world names (custom world names are preserved).\n- MineNight RTP destinations now resolve the MineNightBiomeGen worlds: mine_plains, mine_snow, mine_desert, mine_mushroom, mine_badlands, and mine_end.
- /rtpq uses those same worlds and automatically falls back to mine_* worlds when old world_plain/world_snow defaults are still saved.
- /back now stores the previous position for command/plugin teleports as well as death locations, while avoiding overwriting its own return target.
- /back loads saved positions lazily, so locations in worlds restored by MineNightBiomeGen remain usable after restart.

---

## COLORS.txt

MineNightPerms Color Picker

Open /mnperms, choose Manage Groups, select a role, then choose Role Color or Name Color.
The color picker first asks for a category:
- Gradients: multi-color MiniMessage gradients.
- Solid Colors: regular named or HEX colors.

The same preset catalog is available for both Role Color and Name Color. The settings remain independent, so a role prefix can use one color while the player's name uses another.

Screenshot-inspired presets included:
- Owner Cyan (#16ACCF)
- SR Admin Red (#E63B0C)
- SR Admin Name Gold (#E9B833)
- Napooo Aqua (#01FCE7)
- Dev Admin Purple (purple-to-magenta gradient)
- SR Mod Green (#02F939)

Media role colors:
- Camera (Minecraft Java glyph U+E10D): Media Pink (#E52DBB)
- Plus symbol: Media Cyan (#00C8F0)
- Player name: Media Pink (#E52DBB)

---

## ENTITY_CLEANUP.txt

MineNight 1.7.6 - entity cleanup

The plugin removes player-attributed entities on teleport (2+ blocks or different world),
disconnect, or respawn: placed crystals/other placeable entities, projectiles (including
ender pearls and arrows), and manually dropped items. Entities owned by others stay.

XP orbs are not automatically removed on teleport/disconnect because the server does not
provide reliable ownership for all orbs. Use Paper/Spigot XP orb merging settings for
XP performance. Do not remove all nearby XP: it would delete other players' XP.

This system does not force-load chunks to find entities. Entities already unloaded are
not removed; their tracking references are pruned. Items normally despawn after 10 seconds
(200 ticks) in worlds covered by the MineNightPerformance module.

Configuration: plugins/MineNightAllInOne/entitycleanup/config.yml
Item configuration: plugins/MineNightAllInOne/performance/config.yml
Spawn configuration: plugins/MineNightAllInOne/spawn/config.yml

On join the player is still teleported to the configured spawn but receives no
'Teleported to spawn.' confirmation. Manual /spawn still displays the message.

---

## INSTALL.txt

MineNight All-in-One v1.3.0

Build on Windows: run build.bat with JDK 25 installed.
Replace old MineNightAllInOne.jar, restart your Paper 1.21.11 server.
RTP icons: previous default spawn-egg icons are automatically upgraded to terrain blocks on startup. Custom icons are preserved.
Use /rtpreload or restart after changing RTP config.
PerPlayerKit config is a separate download. Replace plugins/PerPlayerKit/config.yml with it and restart the server.
Tab suggestions work for MineNight commands; third-party commands need tab support from those plugins.

MineNight All-in-One v1.4.0 additions:
/back returns to your saved last death location (except during RTPQueue duels).
/announcement <message> broadcasts a center-screen title to all online players.
Command suggestion filtering is configured in plugins/MineNightAllInOne/utility/config.yml.
Namespaced fallback commands remain supported by the server but are hidden from tab suggestions.
Ban expiry messages differ from manual unban notifications.


Version 1.7.7 spawn behavior:
Players can walk into and out of protected schematic regions normally. Spawn protection still prevents building, breaking, protected interactions, projectile use and PvP in the region. /tpa and /tpahere can place players at the requested destination without trapping them there.


Version 1.7.8 spawn border:
Players can walk and move around freely inside the protected spawn schematic. Touching one of the outermost horizontal border blocks, or moving outside the protected schematic footprint, returns the player to the configured practice spawn (/prac spawn set here). /tpa and /tpahere arrivals are still accepted; touching the border after arrival triggers the return. Schematic admins with Staff Mode enabled are exempt.

Version 1.7.9 spawn and XP notes:
- Join always teleports players to the configured practice spawn. /spawn uses the same saved location.
- Intentional teleports are ignored by the walking-only spawn-border handler; only walking into the horizontal border triggers the return.
- If the configured spawn world is not loaded, run /prac spawn set here while standing at the correct spawn location.
- XP-orb clumping is a Paper/Spigot server setting, not a MineNight command. Follow PAPER_XP_CLUMPING.txt and restart the server.


MEDIA ROLE UPDATE (v1.8.3)
The Media role is migrated automatically when MineNightPerms starts. Its
nametag shows only the pink still-camera symbol, cyan plus sign, and pink
player name. The word "Media" remains the role's management name only.
No manual config edit is required.


MEDIA NAMETAG SPACING UPDATE (v1.8.4)
The Media prefix now uses Minecraft Java's built-in camera glyph U+E10D,
followed immediately by the cyan plus. The standard single gap before the
pink player name remains. Existing Media prefix settings migrate on startup.


MEDIA NAMETAG SPACING UPDATE (v1.8.5)
The Media nametag is now exactly 📹+PlayerName. There are no spaces between the camera, plus, or player name. Other roles retain their normal one-space separator. This is applied in both the custom nametag and vanilla scoreboard fallback.


MEDIA NAMETAG SPACING UPDATE (v1.8.5)
The Media nametag is exactly 📹+PlayerName. There are no inserted spaces between the camera, plus, or player name. Other roles retain their normal one-space separator. The same rule applies to both the custom TextDisplay nametag and the vanilla scoreboard fallback.


MEDIA PLUS GLYPH UPDATE (v1.8.6)
The Media nametag's plus now uses a standalone literal ASCII "+" component in the default Minecraft font, colored cyan. It is not rendered as an icon or special glyph and has no added scaling or emphasis. Camera, plus, and player name remain adjacent.


Version 1.8.9 biome-world integration:
Install MineNightBiomeGen 1.0.3 alongside MineNightAllInOne 1.8.9.
MineNight RTP and /rtpq automatically resolve mine_plains, mine_snow, mine_desert,
mine_mushroom, mine_badlands and mine_end. Existing old RTP config values remain supported.
 /back stores the previous command/plugin teleport location and death location.

---

## KITROOM_FIX.txt

MineNight All-in-One v1.8.8 - Shared Kitroom inventory fix

Players can now freely rearrange items in their own inventory while /kitroom is open.
The upper 45 shared-template slots remain read-only: clicking an item gives a copy and does not consume the template.
Shift-click and collect-to-cursor transfers are blocked so player items cannot be inserted into the shared template and template items cannot be mass-collected.
Drags fully contained in the player's own inventory are allowed. Drags touching the upper shared-template inventory remain blocked.

Build with build.bat (Windows) or build.sh (Linux/macOS) using JDK 21 or newer and Maven 3.9.11 or newer.

---

## KITS.txt

MineNight Kits v1.6.8
/kit - nine saved loadouts and personal enderchests.
Left-click kit chest: equip saved kit.
Right-click kit chest: inspect its loadout; Save Inventory to Kit saves current hotbar, inventory, armor and offhand.
Eye of Ender below each kit: personal 27-slot enderchest for that kit; stored in kits/players.yml.
/kitroom - shared 3-page item selection for every player (45 items/page). Items can be taken without draining the template.
/staffkitroom - staff-only editor for the 3 shared pages. Changes saved when changing pages or closing.
/k1 to /k9, /kit1 to /kit9 - equip kit.
/copy kit <player> <number> - copy a saved kit.
/regear - obtain single-use regear shulker.


Shared /kitroom inventory interaction (v1.8.8):
- Players can use normal clicks and drags to rearrange items in their own inventory while /kitroom is open.
- Clicking one of the top 45 shared item slots still takes a copy without removing the shared template item.
- Shift-click and collect-to-cursor are blocked to protect the shared template from being changed.

---

## MEDIA_ROLE.txt

MineNight Media Role
====================

Built-in group key: media
Display name in administration menus: Media
Nametag prefix: <#E52DBB>📹</#E52DBB><#00C8F0>+</#00C8F0>
Camera: exact video-camera emoji U+1F4F9, pink #E52DBB
Plus: literal default-font + sign, cyan #00C8F0 (built as its own Adventure text component, not MiniMessage markup)
Spacing: no gap between camera and plus; no gap between plus and player name
Player name color: #E52DBB
Priority: 25

The in-world nametag intentionally does NOT show the word MEDIA. It shows
only the pink video-camera symbol, the cyan plus sign, and the pink player name.
The video-camera symbol and plus are formatted as one compact prefix so both
use the same text baseline. The old private-use camera glyph is migrated away.

On startup, MineNightPerms migrates an older Media prefix to the exact requested
video-camera emoji and clears a separate legacy emoji field to prevent duplicate
or extra spacing. Default white role/name colors are migrated to pink. Other
custom administrator color choices are preserved. The group display name stays
Media in the management GUI.

Assign a player from console or as a MineNightPerms administrator:
/mnperms player set role <player> media

The role can also be assigned through /minenightperms -> Assign Roles.
The role is not automatically assigned to any player.

Nametag rendering implementation (v1.8.6):
- The camera and plus are built as separate Adventure components.
- The plus is the exact plain ASCII character "+" using the default Minecraft font, colored cyan.
- No bold, italic, scale, custom glyph, or MiniMessage decoration is applied to the plus.

---

## MEDIA_TABLIST.txt

MineNight Media Tablist

Media player list names use the same compact sequence as the in-world nametag:
- Pink video-camera glyph: 📹
- Cyan normal plus character: +
- Pink player name

There are no spaces between the camera, plus, and player name. Other roles continue using the configured tab player-name template.

---

## PAPER_XP_CLUMPING.txt

MineNight - XP orb clumping (Paper 1.21.11)

This is a server setting, not a MineNight command.

1. Stop the server.
2. Open the server root spigot.yml (not a plugin config).
3. Under the existing world-settings: default: section, add or change only:

    merge-radius:
      exp: 3.0

Keep existing keys and indentation in the file; do not replace the entire spigot.yml.
If a world-specific section overrides merge-radius.exp, update that world section too.
4. Save the file and fully restart the server.

The value is a block radius for combining XP orbs at spawn. It does not make XP fly into players from farther away; it reduces the number of separate XP-orb entities. Paper's entities.behavior.experience-merge-max-value is a cap on the merged orb's XP value, not the merge radius.


MineNight All-in-One 1.8.0 teleport compatibility fix:
Player-initiated MineNight teleports now explicitly use TeleportCause.COMMAND,
matching the successful vanilla minecraft:tp command path. This covers join spawn,
/spawn, TPA, RTP, RTP queue, /back, and the spawn-border return teleport.

---

## PERFORMANCE_SAFE_UPDATE.txt

MineNightAllInOne – conservative performance update (Paper 1.21.11)

- Vanilla nametag scoreboard: group data resolved once per player for each refresh, instead of separately for each viewer scoreboard. Existing team color handling is preserved unchanged.
- TAB: header/footer and player-list name packets sent only when rendered components differ; cache cleared on quit, reload and disable. Dynamic placeholders still evaluated on every update.
- Item despawn: spawn location resolved once per sweep rather than for each item; the 2s/10s rules and scheduling are unchanged.
- RTP/RTpq: NO changes, to avoid disrupting teleport behavior.
- Crystal/anchor combat and explosions: NO changes, to avoid interference with FasterCrystals.
- Death kit, compact loot, TPA, moderation and GUI: NO changes.

This is source-only. Needs compilation and an in-game test before production deployment. Back up existing plugin JAR and configuration before updating.

---

## PVP_OPTIMIZATION_NOTES.txt

MineNight All-in-One v1.7.5 PvP/Performance notes

/vanish - staff-only toggle. Visible to staff with minenight.staff.seevanish. Resets on disconnect/restart.
/totemcheck <player> - staff-only. Consumes one offhand totem, sends the totem animation, and measures until a replacement appears in offhand (max 200 ticks); 30 sec cooldown per target. This is a simulated, non-damaging totem pop and a single result is NOT evidence of automation.

Crystal / Anchor / Consumable (Food) / Crossbow / Pearl optimizer mods on Modrinth usually use CLIENT-SIDE prediction, and cannot be replicated by an ordinary Paper plugin for vanilla clients. This release does not change those vanilla mechanics or claim to have ported the five client mods. Their latency effects depend on ping and client rendering, not primarily plugin RAM.

Performance change implemented: the existing MineNightTotemMonitor loops over observed samples instead of all online players each tick. Its 1-tick scheduled task remains for live observations.

For further work, collect a 60-second Spark profile during a busy crystal/anchor fight, MSPT and heap data, then optimize measured hot spots. Do not force System.gc() or alter projectile/explosion logic without evidence: it can worsen latency and change PvP behavior.

Testing: Source/archive checks only. Build with build.bat and run on staging before replacing the production jar. WorldEdit or FAWE dependency remains optional for schematics.

---

## SCHEMATIC.txt

MineNight Schematic module 1.6.5

Dependency: WorldEdit or compatible FastAsyncWorldEdit. Install a compatible release for Paper 1.21.11.

Put .schem or .schematic in plugins/MineNightAllInOne/mnschematics/
/mnschematic load <name>
/mnschematic paste
/mnschematic <name> protect
/mnschematic staff mode (toggle)
/mnschematic list

The stored schematic region comes from the exact clipboard bounds and paste coordinates, not a manual WorldEdit selection.
Protected regions are persistent in plugins/MineNightAllInOne/mnschematic/regions.yml.
Break/place, explosions, pistons, fire, fluids, buckets, protected interactions, pearls and XP bottles are blocked. Players can freely walk out of the region and use normal command/plugin teleports, including /tpa and /tpahere. Walking is never restricted by spawn protection.

Important limitations: Server console or other plugins can still change blocks directly; normal Bukkit event protection cannot prevent every possible plugin-driven WorldEdit or direct NMS modification. The protection is cuboid, not an arbitrary shape. Only the last paste in the current session can be protected.

Use /prac spawn set here to set a spawn position inside the protected area.

---

## THEME.txt

MineNight Skin Blue Theme

Base: #344BA0
Deep blue: #4B63C4
Primary: #6685E8
Highlight: #91B2FF
Muted text: #B7C7E8
Secondary text: #8298C4

Updated source code and bundled default configuration messages, GUI text, announcement title/subtitle, moderation notices including unban, TAB, MOTD, chat separators, join/quit, RTP, RTPQ, TPA, spawn, settings, and permissions interface.

Existing YAML configuration files on the Minecraft server are not automatically overwritten by these defaults. Back up and update your existing plugins/MineNightAllInOne/ module configs as needed. Custom group colors already saved in perms.yml are preserved.

---

## VANISH.txt

MineNight Vanish

Command: /vanish
Permission: minenight.staff.vanish (default: op)

When enabled:
- The player can fly until vanish is disabled.
- The player's previous flight/allow-flight state is restored when vanish is disabled.
- Every non-operator is unable to see the vanished player.
- Server operators can still see the vanished player.
- New non-operator joins are also kept from seeing players who are vanished.
- The attached custom nametag display is hidden/suspended to avoid a floating label revealing the player.
- Quit announcements are suppressed if the player disconnects while vanished.

Vanish state is session-only. Disconnecting or disabling the plugin clears it.
