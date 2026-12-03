package de.minenight.pracspawn;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.Locale;
import java.util.concurrent.CompletionException;
import java.util.logging.Level;

public final class MineNightPracticeSpawn extends de.minenight.allinone.MineNightModule implements Listener, CommandExecutor {
    private final MiniMessage mini = MiniMessage.miniMessage();
    private org.bukkit.scheduler.BukkitTask snowTask;
    private static final double SNOW_RADIUS = 100.0;
    private final java.util.Set<java.util.UUID> weatherPlayers = new java.util.HashSet<>();

    private boolean snowEnabled() {
        return "snow".equalsIgnoreCase(getConfig().getString("settings.weather", "clear"));
    }

    private boolean spawnWorld(World world) {
        Location center = spawn();
        return center != null && center.getWorld().equals(world);
    }

    private void prepareSnowBiome(org.bukkit.Chunk chunk, Location center, boolean resend) {
        int x0 = chunk.getX() << 4, z0 = chunk.getZ() << 4;
        if (Math.abs(x0 + 8 - center.getX()) > 144 || Math.abs(z0 + 8 - center.getZ()) > 144) return;
        World world = chunk.getWorld();
        boolean changed = false;
        for (int x = x0; x < x0 + 16; x += 4)
            for (int z = z0; z < z0 + 16; z += 4)
                for (int y = world.getMinHeight(); y < world.getMaxHeight(); y += 4)
                    if (!world.getBiome(x, y, z).equals(org.bukkit.block.Biome.SNOWY_PLAINS)) {
                        world.setBiome(x, y, z, org.bukkit.block.Biome.SNOWY_PLAINS);
                        changed = true;
                    }
        if (changed && resend) world.refreshChunk(chunk.getX(), chunk.getZ());
    }

    private void clearWorldWeather(World world) {
        if (world.isThundering()) world.setThundering(false);
        if (world.hasStorm()) world.setStorm(false);
    }

    private void updatePlayerWeather(Player player, Location center) {
        boolean inside = center != null && player.getWorld().equals(center.getWorld());
        if (inside) {
            double dx = player.getLocation().getX() - center.getX(), dz = player.getLocation().getZ() - center.getZ();
            inside = dx * dx + dz * dz <= SNOW_RADIUS * SNOW_RADIUS;
        }
        if (inside && snowEnabled()) {
            if (weatherPlayers.add(player.getUniqueId()) || player.getPlayerWeather() != org.bukkit.WeatherType.DOWNFALL)
                player.setPlayerWeather(org.bukkit.WeatherType.DOWNFALL);
        } else if (weatherPlayers.remove(player.getUniqueId())) {
            player.resetPlayerWeather();
        }
    }

    private void refreshSnow() {
        if (snowTask != null) snowTask.cancel();
        Location center = spawn();
        if (center != null) {
            clearWorldWeather(center.getWorld());
            if (snowEnabled()) for (org.bukkit.Chunk chunk : center.getWorld().getLoadedChunks())
                prepareSnowBiome(chunk, center, true);
        }
        for (Player player : Bukkit.getOnlinePlayers()) updatePlayerWeather(player, center);
        snowTask = Bukkit.getScheduler().runTaskTimer(core(), () -> {
            Location location = spawn();
            if (location != null) clearWorldWeather(location.getWorld());
            for (Player player : Bukkit.getOnlinePlayers()) updatePlayerWeather(player, location);
        }, 1L, 10L);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawnWeather(org.bukkit.event.weather.WeatherChangeEvent event) {
        if (event.toWeatherState() && spawnWorld(event.getWorld())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawnThunder(org.bukkit.event.weather.ThunderChangeEvent event) {
        if (event.toThunderState() && spawnWorld(event.getWorld())) event.setCancelled(true);
    }

    @EventHandler public void onSnowChunk(org.bukkit.event.world.ChunkLoadEvent event) {
        Location center = spawn();
        if (snowEnabled() && center != null && center.getWorld().equals(event.getWorld()))
            prepareSnowBiome(event.getChunk(), center, false);
    }

    @EventHandler public void onSnowQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        if (weatherPlayers.remove(event.getPlayer().getUniqueId())) event.getPlayer().resetPlayerWeather();
    }

    @EventHandler public void onSnowWorldChange(org.bukkit.event.player.PlayerChangedWorldEvent event) {
        if (weatherPlayers.remove(event.getPlayer().getUniqueId())) event.getPlayer().resetPlayerWeather();
        updatePlayerWeather(event.getPlayer(), spawn());
    }

    @Override public void onDisable() {
        if (snowTask != null) { snowTask.cancel(); snowTask = null; }
        for (Player player : Bukkit.getOnlinePlayers())
            if (weatherPlayers.remove(player.getUniqueId())) player.resetPlayerWeather();
        weatherPlayers.clear();
    }
    @Override public void onEnable() {
        saveDefaultConfig();
        migrateDefaultSpawnToVoid();
        Bukkit.getPluginManager().registerEvents(this, core());
        getCommand("prac").setExecutor(this);
        getCommand("spawn").setExecutor(this);
        getCommand("mnspawn").setExecutor(this);
        refreshSnow();
    }
    private void migrateDefaultSpawnToVoid() {
        String configuredWorld = getConfig().getString("spawn.world", "world");
        if (configuredWorld == null || !configuredWorld.equalsIgnoreCase("world")) return;

        de.minenight.allinone.MineNightModule voidModule = core().module("void");
        if (voidModule == null) return;

        String voidWorldName = voidModule.getConfig().getString("destination.world", "minenight_void");
        World voidWorld = Bukkit.getWorld(voidWorldName);
        if (voidWorld == null) {
            getLogger().warning("Cannot migrate the default spawn: Void world '" + voidWorldName + "' is not loaded.");
            return;
        }

        getConfig().set("spawn.world", voidWorldName);
        getConfig().set("spawn.x", voidModule.getConfig().getDouble("destination.x", voidWorld.getSpawnLocation().getX()));
        getConfig().set("spawn.y", voidModule.getConfig().getDouble("destination.y", voidWorld.getSpawnLocation().getY()));
        getConfig().set("spawn.z", voidModule.getConfig().getDouble("destination.z", voidWorld.getSpawnLocation().getZ()));
        getConfig().set("spawn.yaw", voidModule.getConfig().getDouble("destination.yaw", 0.0));
        getConfig().set("spawn.pitch", voidModule.getConfig().getDouble("destination.pitch", 0.0));
        saveConfig();
        getLogger().info("Migrated the default practice spawn to Void destination: " + voidWorldName
                + " " + getConfig().getDouble("spawn.x") + " "
                + getConfig().getDouble("spawn.y") + " " + getConfig().getDouble("spawn.z"));
    }

    public Location spawn() {
        World world = Bukkit.getWorld(getConfig().getString("spawn.world", "world"));
        if (world == null) return null;
        return new Location(world, getConfig().getDouble("spawn.x"), getConfig().getDouble("spawn.y"), getConfig().getDouble("spawn.z"), (float)getConfig().getDouble("spawn.yaw"), (float)getConfig().getDouble("spawn.pitch"));
    }
    public void sendSpawn(Player player) {
        sendSpawn(player, true);
    }
    private void sendSpawn(Player player, boolean notify) {
        Location location = spawn();
        if (location == null) {
            tell(player, "no-spawn");
            getLogger().warning("Cannot teleport " + player.getName() + ": configured spawn world '" +
                    getConfig().getString("spawn.world", "world") + "' is not loaded.");
            return;
        }

        Location origin = player.getLocation().clone();
        World targetWorld = location.getWorld();
        int chunkX = location.getBlockX() >> 4;
        int chunkZ = location.getBlockZ() >> 4;

        getLogger().info("Preparing spawn teleport for " + player.getName()
                + ": from=" + format(origin)
                + " to=" + format(location)
                + " targetChunk=" + chunkX + "," + chunkZ
                + " loadedBeforeRequest=" + targetWorld.isChunkLoaded(chunkX, chunkZ));

        try {
            targetWorld.getChunkAtAsync(location).whenComplete((chunk, chunkError) ->
                    Bukkit.getScheduler().runTask(core(), () -> {
                        if (!player.isOnline()) return;

                        if (chunkError != null || chunk == null) {
                            getLogger().log(Level.SEVERE, "Could not load spawn chunk for " + player.getName()
                                    + ": " + format(location), chunkError);
                            tell(player, "no-spawn");
                            return;
                        }

                        if (!targetWorld.isChunkLoaded(chunkX, chunkZ)) {
                            getLogger().warning("Spawn chunk future completed but chunk is not loaded for "
                                    + player.getName() + ": " + chunkX + "," + chunkZ);
                            tell(player, "no-spawn");
                            return;
                        }

                        boolean success;
                        try {
                            success = player.teleport(location, PlayerTeleportEvent.TeleportCause.COMMAND);
                        } catch (Throwable error) {
                            getLogger().log(Level.SEVERE, "Synchronous spawn teleport threw for "
                                    + player.getName() + " from=" + format(origin)
                                    + " to=" + format(location), error);
                            tell(player, "no-spawn");
                            return;
                        }

                        if (!success) {
                            getLogger().warning("Spawn teleport returned false after the destination chunk was loaded."
                                    + " player=" + player.getName()
                                    + " from=" + format(origin)
                                    + " current=" + format(player.getLocation())
                                    + " to=" + format(location)
                                    + " chunk=" + chunkX + "," + chunkZ
                                    + " chunkLoaded=" + targetWorld.isChunkLoaded(chunkX, chunkZ));
                            tell(player, "no-spawn");
                            return;
                        }

                        getLogger().info("Spawn teleport succeeded for " + player.getName()
                                + " at " + format(player.getLocation()));
                        if (notify) tell(player, "arrived");
                    }));
        } catch (Throwable error) {
            getLogger().log(Level.SEVERE, "Failed to request spawn chunk for " + player.getName()
                    + " at " + format(location), error);
            tell(player, "no-spawn");
        }
    }
    private String format(Location location) {
        return location.getWorld().getName() + " "
                + String.format(Locale.ROOT, "%.2f %.2f %.2f",
                location.getX(), location.getY(), location.getZ());
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("mnspawn")) {
            if (!sender.hasPermission("minenightspawn.admin")) { tell(sender, "no-permission"); return true; }
            if (args.length != 2 || !args[0].equalsIgnoreCase("weather")) { tell(sender, "weather-usage"); return true; }
            String mode = args[1].toLowerCase(Locale.ROOT);
            if (mode.equals("status")) {
                sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Spawn weather: " + getConfig().getString("settings.weather", "clear")));
                return true;
            }
            if (mode.equals("off")) mode = "clear";
            if (!mode.equals("snow") && !mode.equals("clear")) { tell(sender, "weather-usage"); return true; }
            getConfig().set("settings.weather", mode);
            saveConfig();
            refreshSnow();
            tell(sender, mode.equals("snow") ? "weather-snow" : "weather-clear");
            return true;
        }
        if (command.getName().equalsIgnoreCase("prac")) {
            if (!sender.hasPermission("minenightspawn.admin")) { tell(sender,"no-permission"); return true; }
            if (!(sender instanceof Player player)) { sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Player only.")); return true; }
            if (args.length != 3 || !args[0].equalsIgnoreCase("spawn") || !args[1].equalsIgnoreCase("set") || !args[2].equalsIgnoreCase("here")) { tell(sender,"usage"); return true; }
            Location loc = player.getLocation();
            getConfig().set("spawn.world",loc.getWorld().getName());
            getConfig().set("spawn.x",loc.getX()); getConfig().set("spawn.y",loc.getY()); getConfig().set("spawn.z",loc.getZ());
            getConfig().set("spawn.yaw",loc.getYaw()); getConfig().set("spawn.pitch",loc.getPitch());
            saveConfig(); refreshSnow(); tell(player,"set"); return true;
        }
        if (!(sender instanceof Player player)) { sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Player only.")); return true; }
        if (de.minenight.tiertest.TierTestModule.locked(player)) { player.sendMessage(de.minenight.allinone.MineNightMessages.format("§cYou are in a tier test.")); return true; }
        if (!player.hasPermission("minenightspawn.use")) { tell(player,"no-permission"); return true; }
        if (!getConfig().getBoolean("settings.spawn-command-allowed-during-combat",false) && player.getScoreboardTags().contains("minenight_rtpq_duel")) { tell(player,"combat"); return true; }
        sendSpawn(player); return true;
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        
        
        Bukkit.getScheduler().runTaskLater(core(), () -> {
            if (event.getPlayer().isOnline() && !de.minenight.tiertest.TierTestModule.locked(event.getPlayer())) sendSpawn(event.getPlayer(), false);
        }, 5L);
    }
    @EventHandler(priority=EventPriority.HIGH) public void onRespawn(PlayerRespawnEvent event) {
        if (de.minenight.tiertest.TierTestModule.protectedInventory(event.getPlayer()) || de.minenight.events.MineNightEvents.locked(event.getPlayer())) return;
        if (!getConfig().getBoolean("settings.override-respawn-location",true)) return;
        Location location = spawn();
        if (location != null) event.setRespawnLocation(location);
    }
    private void tell(CommandSender sender,String key) {
        sender.sendMessage(de.minenight.allinone.MineNightMessages.format(mini.deserialize(getConfig().getString("messages."+key,"<#6685E8>"+key))));
    }
}
