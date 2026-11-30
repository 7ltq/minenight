package de.minenight.performance;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class MineNightPerformance extends de.minenight.allinone.MineNightModule implements Listener {
    private final Map<UUID, Item> trackedItems = new HashMap<>();
    private final Map<UUID, Long> itemFirstSeen = new HashMap<>();
    private static final NamespacedKey ITEM_FIRST_SEEN = new NamespacedKey("minenight", "item_first_seen");
    private BukkitTask reconcileTask;
    private MineNightEntityCleanup entityCleanup;
    private long discoveredByReconcile;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private BukkitTask sweepTask;
    private int despawnTicks;
    private int spawnDespawnTicks;
    private double spawnRadiusSquared;
    private double spawnVerticalRange;
    private boolean despawnEnabled;
    private boolean blockPluginCommands;
    private boolean hidePluginCommands;
    private Set<String> excludedWorlds;
    private Set<String> excludedMaterials;
    private long removedItems;
    private boolean noMobsEnabled;
    private Set<String> mobExcludedWorlds;
    private boolean allowCustomMobSpawns;
    private long blockedMobs;
    private boolean blockDropsEnabled;
    private Set<String> dropExcludedWorlds;
    private long suppressedBlockDrops;
    private final Map<String, Long> recentlyBrokenBlocks = new HashMap<>();
    private long lastBrokenCleanup;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        migrateEntityCleanup();
        loadOptions();
        Bukkit.getPluginManager().registerEvents(this, core());
        entityCleanup = new MineNightEntityCleanup(this);
        entityCleanup.start();
        getLogger().info("MineNightPerformance enabled. Item despawn: " + (despawnEnabled ? despawnTicks / 20 + " seconds outside spawn; " + spawnDespawnTicks / 20 + " seconds at spawn" : "disabled"));
    }

    @Override
    public void onDisable() {
        if (entityCleanup != null) entityCleanup.stop();
        if (sweepTask != null) sweepTask.cancel();
        if (reconcileTask != null) reconcileTask.cancel();
        sweepTask = null;
        reconcileTask = null;
        trackedItems.clear();
        itemFirstSeen.clear();
        recentlyBrokenBlocks.clear();
    }

    private void migrateEntityCleanup() {
        if (getConfig().contains("entity-cleanup.migrated", true)) return;
        java.io.File legacy = new java.io.File(core().getDataFolder(), "entitycleanup/config.yml");
        if (legacy.isFile()) {
            var old = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(legacy);
            for (String key : java.util.List.of("enabled", "on-teleport", "on-disconnect", "on-respawn", "minimum-teleport-distance-blocks", "max-tracked-per-player")) {
                if (!getConfig().contains("entity-cleanup." + key, true) && old.contains(key, true))
                    getConfig().set("entity-cleanup." + key, old.get(key));
            }
        }
        getConfig().set("entity-cleanup.migrated", true);
        saveConfig();
    }

    private void loadOptions() {
        blockDropsEnabled = getConfig().getBoolean("block-drops.disabled", true);
        dropExcludedWorlds = normalize(getConfig().getStringList("block-drops.excluded-worlds"));
        noMobsEnabled = getConfig().getBoolean("mobs.block-spawning", true);
        mobExcludedWorlds = normalize(getConfig().getStringList("mobs.excluded-worlds"));
        allowCustomMobSpawns = getConfig().getBoolean("mobs.allow-custom-spawns", false);
        despawnEnabled = getConfig().getBoolean("items.enabled", true);
        int seconds = Math.max(1, Math.min(3600, getConfig().getInt("items.despawn-seconds", 10)));
        despawnTicks = seconds * 20;
        spawnDespawnTicks = Math.max(1, Math.min(3600, getConfig().getInt("items.spawn.despawn-seconds", 2))) * 20;
        double spawnRadius = Math.max(0, getConfig().getDouble("items.spawn.radius", 32.0));
        spawnRadiusSquared = spawnRadius * spawnRadius;
        spawnVerticalRange = Math.max(0, getConfig().getDouble("items.spawn.vertical-range", 24.0));
        excludedWorlds = normalize(getConfig().getStringList("items.excluded-worlds"));
        excludedMaterials = normalize(getConfig().getStringList("items.excluded-materials"));
        blockPluginCommands = getConfig().getBoolean("commands.block-plugin-list", true);
        hidePluginCommands = getConfig().getBoolean("commands.hide-plugin-list-suggestions", true);
        if (sweepTask != null) sweepTask.cancel();
        if (reconcileTask != null) reconcileTask.cancel();
        sweepTask = null;
        reconcileTask = null;
        trackedItems.clear();
        itemFirstSeen.clear();
        if (despawnEnabled) {
            reconcileItems();
            sweepTask = Bukkit.getScheduler().runTaskTimer(core(), this::sweepItems, 5L, 5L);
            reconcileTask = Bukkit.getScheduler().runTaskTimer(core(), this::reconcileItems, 40L, 40L);
        }
    }

    private Set<String> normalize(Iterable<String> values) {
        Set<String> result = new HashSet<>();
        for (String value : values) result.add(value.toLowerCase(Locale.ROOT));
        return result;
    }

    private boolean eligible(Item item) {
        return despawnEnabled
            && !excludedWorlds.contains(item.getWorld().getName().toLowerCase(Locale.ROOT))
            && !excludedMaterials.contains(item.getItemStack().getType().name().toLowerCase(Locale.ROOT));
    }

    private void track(Item item) {
        if (!eligible(item) || item.isDead()) return;
        UUID id = item.getUniqueId();
        trackedItems.put(id, item);
        if (itemFirstSeen.containsKey(id)) return;
        long now = System.currentTimeMillis();
        Long saved = item.getPersistentDataContainer().get(ITEM_FIRST_SEEN, PersistentDataType.LONG);
        long first = saved != null && saved > 0 && saved <= now
            ? saved : now - Math.max(0L, (long) item.getTicksLived() * 50L);
        itemFirstSeen.put(id, first);
        item.getPersistentDataContainer().set(ITEM_FIRST_SEEN, PersistentDataType.LONG, first);
    }

    private void untrack(Item item) {
        UUID id = item.getUniqueId();
        trackedItems.remove(id);
        itemFirstSeen.remove(id);
    }

    private void reconcileItems() {
        if (!despawnEnabled) return;
        for (World world : Bukkit.getWorlds()) {
            if (excludedWorlds.contains(world.getName().toLowerCase(Locale.ROOT))) continue;
            for (Item item : world.getEntitiesByClass(Item.class)) {
                if (!trackedItems.containsKey(item.getUniqueId()) && eligible(item) && item.isValid()) {
                    track(item);
                    discoveredByReconcile++;
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onItemSpawn(ItemSpawnEvent event) {
        track(event.getEntity());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onPlayerDrop(PlayerDropItemEvent event) {
        track(event.getItemDrop());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityAdded(EntityAddToWorldEvent event) {
        if (event.getEntity() instanceof Item item) track(item);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityRemoved(EntityRemoveFromWorldEvent event) {
        if (event.getEntity() instanceof Item item) untrack(item);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        if (!despawnEnabled) return;
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Item item) track(item);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesUnload(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Item item) untrack(item);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onItemMerge(ItemMergeEvent event) {
        Item source = event.getEntity();
        Item target = event.getTarget();
        if (!eligible(target)) return;
        track(source);
        track(target);
        long now = System.currentTimeMillis();
        long first = Math.min(itemFirstSeen.getOrDefault(source.getUniqueId(), now),
            itemFirstSeen.getOrDefault(target.getUniqueId(), now));
        itemFirstSeen.put(target.getUniqueId(), first);
        target.getPersistentDataContainer().set(ITEM_FIRST_SEEN, PersistentDataType.LONG, first);
    }

    private void sweepItems() {
        long now = System.currentTimeMillis();
        org.bukkit.Location configuredSpawn = null;
        de.minenight.allinone.MineNightModule spawnModule = core().module("spawn");
        if (spawnModule instanceof de.minenight.pracspawn.MineNightPracticeSpawn practiceSpawn) {
            configuredSpawn = practiceSpawn.spawn();
        }
        Iterator<Map.Entry<UUID, Item>> iterator = trackedItems.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Item> entry = iterator.next();
            Item item = entry.getValue();
            UUID id = entry.getKey();
            if (!item.isValid() || item.isDead() || !eligible(item)) {
                iterator.remove();
                itemFirstSeen.remove(id);
                continue;
            }
            long ageMillis = Math.max(0L, now - itemFirstSeen.getOrDefault(id, now));
            if (ageMillis >= itemDespawnTicks(item, configuredSpawn) * 50L) {
                iterator.remove();
                itemFirstSeen.remove(id);
                item.remove();
                removedItems++;
            }
        }
    }

    private int itemDespawnTicks(Item item, org.bukkit.Location spawn) {
        if (spawnRadiusSquared <= 0) return despawnTicks;
        if (spawn == null || spawn.getWorld() != item.getWorld()) return despawnTicks;
        org.bukkit.Location location = item.getLocation();
        double dx = location.getX() - spawn.getX();
        double dz = location.getZ() - spawn.getZ();
        if (Math.abs(location.getY() - spawn.getY()) > spawnVerticalRange) return despawnTicks;
        return dx * dx + dz * dz <= spawnRadiusSquared ? spawnDespawnTicks : despawnTicks;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        if (!noMobsEnabled) return;
        LivingEntity entity = event.getEntity();
        if (entity instanceof Player || entity instanceof ArmorStand) return;
        if (mobExcludedWorlds.contains(entity.getWorld().getName().toLowerCase(Locale.ROOT))) return;
        if (allowCustomMobSpawns && event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM) return;
        event.setCancelled(true);
        blockedMobs++;
    }

    private boolean blockDropsIn(World world) {
        return blockDropsEnabled && !dropExcludedWorlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    private boolean tierBlockDrops(org.bukkit.Location location) {
        return core().module("tiertest") instanceof de.minenight.tiertest.TierTestModule tier
            && tier.allowsBlockDrops(location);
    }

    private boolean tierBlockDrops(org.bukkit.entity.Player player, org.bukkit.Location location) {
        return core().module("tiertest") instanceof de.minenight.tiertest.TierTestModule tier
            && tier.allowsBlockDrops(player, location);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!blockDropsIn(event.getBlock().getWorld()) || tierBlockDrops(event.getPlayer(), event.getBlock().getLocation())) return;
        event.setDropItems(false);
        suppressedBlockDrops++;
        markBroken(event.getBlock().getLocation());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDropItem(BlockDropItemEvent event) {
        if (!blockDropsIn(event.getBlock().getWorld()) || tierBlockDrops(event.getPlayer(), event.getBlock().getLocation())) return;
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (!blockDropsIn(event.getLocation().getWorld()) || tierBlockDrops(event.getLocation())) return;
        event.setYield(0.0f);
        suppressedBlockDrops += event.blockList().size();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (!blockDropsIn(event.getBlock().getWorld()) || tierBlockDrops(event.getBlock().getLocation())) return;
        event.setYield(0.0f);
        suppressedBlockDrops += event.blockList().size();
    }

    private String brokenKey(org.bukkit.Location location) {
        return location.getWorld().getUID() + ":" + location.getBlockX() + ":" + location.getBlockY() + ":" + location.getBlockZ();
    }

    private void markBroken(org.bukkit.Location location) {
        recentlyBrokenBlocks.put(brokenKey(location), System.currentTimeMillis() + 250L);
        if (recentlyBrokenBlocks.size() > 4096 || System.currentTimeMillis() - lastBrokenCleanup > 1000L) {
            lastBrokenCleanup = System.currentTimeMillis();
            recentlyBrokenBlocks.entrySet().removeIf(entry -> entry.getValue() < lastBrokenCleanup);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockItemSpawn(ItemSpawnEvent event) {
        Item item = event.getEntity();
        if (!blockDropsIn(item.getWorld()) || de.minenight.allinone.DeathDropEffects.isDeathDrop(item)) return;
        org.bukkit.Location location = item.getLocation();
        if (tierBlockDrops(location)) return;
        long now = System.currentTimeMillis();
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            String key = brokenKey(location.clone().add(x, y, z));
            Long expires = recentlyBrokenBlocks.get(key);
            if (expires != null && expires >= now) {
                event.setCancelled(true);
                return;
            }
        }
    }

    private void sendDropStatus(CommandSender sender) {
        sender.sendMessage(de.minenight.allinone.MineNightMessages.format(miniMessage.deserialize("<#B7C7E8>Block drops: "
            + (blockDropsEnabled ? "<#6685E8>DISABLED" : "<#91B2FF>ENABLED") + "<#B7C7E8>. Suppressed blocks: <white>" + suppressedBlockDrops)));
    }

    private boolean runNoBlockDrops(CommandSender sender, String[] args) {
        if (sender instanceof Player player && !player.isOp()) {
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format(miniMessage.deserialize(getConfig().getString("messages.no-permission", "<#6685E8>No permission."))));
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            sendDropStatus(sender);
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Usage: /mnperf drops <on|off|status>"));
            return true;
        }
        if (!args[0].equalsIgnoreCase("on") && !args[0].equalsIgnoreCase("off")) {
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Usage: /mnperf drops <on|off|status>"));
            return true;
        }
        blockDropsEnabled = args[0].equalsIgnoreCase("on");
        getConfig().set("block-drops.disabled", blockDropsEnabled);
        saveConfig();
        sendDropStatus(sender);
        return true;
    }

    private void sendMobStatus(CommandSender sender) {
        sender.sendMessage(de.minenight.allinone.MineNightMessages.format(miniMessage.deserialize("<#B7C7E8>Mob spawning: "
            + (noMobsEnabled ? "<#6685E8>BLOCKED" : "<#91B2FF>ALLOWED") + "<#B7C7E8>. Blocked so far: <white>" + blockedMobs)));
    }

    private boolean runNoMobs(CommandSender sender, String[] args) {
        if (sender instanceof Player player && !player.isOp()) {
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format(miniMessage.deserialize(getConfig().getString("messages.no-permission", "<#6685E8>You do not have permission to use this command."))));
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            sendMobStatus(sender);
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Usage: /mnperf mobs <on|off|status>"));
            return true;
        }
        if (!args[0].equalsIgnoreCase("on") && !args[0].equalsIgnoreCase("off")) {
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Usage: /mnperf mobs <on|off|status>"));
            return true;
        }
        noMobsEnabled = args[0].equalsIgnoreCase("on");
        getConfig().set("mobs.block-spawning", noMobsEnabled);
        saveConfig();
        sendMobStatus(sender);
        return true;
    }

    private boolean isPluginListCommand(String input) {
        String command = input.stripLeading().split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        if (command.startsWith("/")) command = command.substring(1);
        int colon = command.lastIndexOf(':');
        if (colon >= 0) command = command.substring(colon + 1);
        return command.equals("plugins") || command.equals("pl");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!blockPluginCommands || event.getPlayer().isOp()) return;
        if (!isPluginListCommand(event.getMessage())) return;
        event.setCancelled(true);
        event.getPlayer().sendMessage(de.minenight.allinone.MineNightMessages.format(miniMessage.deserialize(getConfig().getString("messages.no-permission", "<#6685E8>You do not have permission to use this command."))));
    }

    @EventHandler
    public void onCommandSuggestions(PlayerCommandSendEvent event) {
        if (!hidePluginCommands || event.getPlayer().isOp()) return;
        event.getCommands().removeIf(this::isPluginListCommand);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player) || player.isOp()) {
            if (args.length > 0 && args[0].equalsIgnoreCase("drops")) {
                return runNoBlockDrops(sender, java.util.Arrays.copyOfRange(args, 1, args.length));
            }
            if (args.length > 0 && args[0].equalsIgnoreCase("mobs")) {
                return runNoMobs(sender, java.util.Arrays.copyOfRange(args, 1, args.length));
            }
            if (args.length > 0 && args[0].equalsIgnoreCase("optimizer")) {
                if (core().module("playeroptimizer") instanceof de.minenight.playeroptimizer.MineNightPlayerOptimizer optimizer)
                    return optimizer.onCommand(sender, command, label, java.util.Arrays.copyOfRange(args, 1, args.length));
                return true;
            }
            if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
                reloadConfig();
                loadOptions();
                if (entityCleanup != null) entityCleanup.reload();
                sender.sendMessage(de.minenight.allinone.MineNightMessages.format(miniMessage.deserialize("<#91B2FF>Configuration reloaded.")));
                return true;
            }
            Runtime runtime = Runtime.getRuntime();
            long used = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024);
            long allocated = runtime.totalMemory() / (1024 * 1024);
            long max = runtime.maxMemory() / (1024 * 1024);
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format(miniMessage.deserialize("<#B7C7E8>Performance")));
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Memory: " + used + " / " + allocated + " MiB allocated (max " + max + " MiB)"));
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Tracked dropped items: " + trackedItems.size() + " | Removed: " + removedItems + " | Recovered tracking: " + discoveredByReconcile));
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Item lifetime: " + (despawnEnabled ? despawnTicks / 20 + " seconds outside spawn, " + spawnDespawnTicks / 20 + " seconds within " + Math.sqrt(spawnRadiusSquared) + " blocks of /prac spawn" : "disabled")));
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Mob spawning: " + (noMobsEnabled ? "blocked" : "allowed") + " | Spawns blocked: " + blockedMobs));
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Block drops: " + (blockDropsEnabled ? "disabled" : "enabled") + " | Suppressed blocks: " + suppressedBlockDrops));
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Usage: /mnperf [reload|mobs on|mobs off|mobs status|drops on|drops off|drops status|optimizer [reload]]"));
        } else {
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format(miniMessage.deserialize(getConfig().getString("messages.no-permission", "<#6685E8>You do not have permission to use this command."))));
        }
        return true;
    }
}
