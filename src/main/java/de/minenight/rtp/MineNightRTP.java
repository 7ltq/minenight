package de.minenight.rtp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class MineNightRTP extends de.minenight.allinone.MineNightModule implements Listener, CommandExecutor, TabCompleter {
    private static final List<String> BIOMES = List.of("plain", "snow", "desert", "mushroom", "badlands", "cherry", "flat");
    private static final java.util.Map<String, String> GENERATED_WORLD_NAMES = java.util.Map.of(
            "plain", "plains_world",
            "snow", "snow_world",
            "desert", "desert_world",
            "mushroom", "mushroom_world",
            "badlands", "badlands_world",
            "cherry", "cherry_world",
            "flat", "flat_world"
    );
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final Set<UUID> inProgress = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        upgradeLegacyIcons();
        upgradeLayout();
        upgradeLegacyWorldNames();
        removeEndDestination();
        Bukkit.getPluginManager().registerEvents(this, core());
        for (String command : List.of("rtp", "rtpgui", "rtpreload")) {
            var registered = getCommand(command);
            if (registered != null) {
                registered.setExecutor(this);
                registered.setTabCompleter(this);
            }
        }
    }

    private void upgradeLayout() {
        boolean changed=false;
        for(String biome:BIOMES){
            String path="destinations."+biome+".slot";
            if(getConfig().getInt(path,-1)!=defaultSlot(biome)){getConfig().set(path,defaultSlot(biome));changed=true;}
        }
        String p="destinations.flat.";
        if(!getConfig().contains(p+"world",true)){
            getConfig().set(p+"world","flat_world");getConfig().set(p+"enabled",true);
            getConfig().set(p+"icon","NETHERITE_BLOCK");getConfig().set(p+"display-name","<#91B2FF>Flat");getConfig().set(p+"plain-name","Flat");
            changed=true;
        }
        if(changed)saveConfig();
    }
    private void upgradeLegacyWorldNames() {
        java.util.Map<String, String> legacy = java.util.Map.of(
                "plain", "plains_world",
                "snow", "snow_world",
                "desert", "desert_world",
                "mushroom", "mushroom_world",
                "badlands", "badlands_world",
            "cherry", "cherry_world"
        );
        boolean changed = false;
        for (var entry : legacy.entrySet()) {
            String path = "destinations." + entry.getKey() + ".world";
            String current = getConfig().getString(path, "");
            if (current == null) current = "";
            String generated = GENERATED_WORLD_NAMES.get(entry.getKey());
            if (generated != null && (current.isBlank() || current.startsWith("mine_") || current.equalsIgnoreCase("world_" + entry.getKey()) || current.equalsIgnoreCase(entry.getKey() + "_world"))) {
                getConfig().set(path, generated);
                changed = true;
            }
        }
        if (changed) saveConfig();
    }

    private void removeEndDestination() {
        if (getConfig().contains("destinations.end", true)) {
            getConfig().set("destinations.end", null);
            saveConfig();
        }
    }

    private void upgradeLegacyIcons() {
        java.util.Map<String, String> previous = java.util.Map.of(
            "plain", "FROG_SPAWN_EGG",
            "snow", "POLAR_BEAR_SPAWN_EGG",
            "desert", "CAMEL_SPAWN_EGG",
            "mushroom", "MOOSHROOM_SPAWN_EGG",
            "badlands", "ARMADILLO_SPAWN_EGG"
        );
        boolean changed = false;
        for (String biome : BIOMES) {
            String path = "destinations." + biome + ".icon";
            String previousIcon = previous.get(biome);
            String configuredIcon = getConfig().getString(path, "");
            if (previousIcon != null && configuredIcon != null && previousIcon.equalsIgnoreCase(configuredIcon)) {
                getConfig().set(path, defaultIcon(biome));
                changed = true;
            }
        }
        if (changed) saveConfig();
    }

    @Override
    public void onDisable() {
        inProgress.clear();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("rtpreload")) {
            if (!sender.hasPermission("minenightrtp.admin")) {
                reply(sender, "no-permission");
                return true;
            }
            reloadConfig();
            upgradeLayout();
            upgradeLegacyWorldNames();
            removeEndDestination();
            reply(sender, "reloaded");
            return true;
        }
        if (!(sender instanceof Player player)) {
            reply(sender, "player-only");
            return true;
        }
        if (!player.hasPermission("minenightrtp.use")) {
            reply(player, "no-permission");
            return true;
        }
        if (name.equals("rtpgui")) {
            openGui(player);
            return true;
        }
        if (args.length == 0) {
            startTeleport(player, "plain");
            return true;
        }
        if (args.length == 1) {
            String selected = args[0].toLowerCase(Locale.ROOT);
            if (selected.equals("plains")) selected = "plain";
            if (BIOMES.contains(selected)) {
                startTeleport(player, selected);
                return true;
            }
        }
        reply(player, "rtp-usage");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("rtp") || args.length != 1 || !sender.hasPermission("minenightrtp.use")) return List.of();
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return List.of("plains", "snow", "desert", "mushroom", "badlands", "cherry", "flat")
                .stream().filter(b -> b.startsWith(prefix)).toList();
    }

    private void openGui(Player player) {
        MenuHolder holder = new MenuHolder();
        Inventory inventory = Bukkit.createInventory(holder, 27, format(getConfig().getString("gui.title", "<gradient:#4B63C4:#91B2FF>MineNight RTP</gradient>")));
        holder.inventory = inventory;
        if (getConfig().getBoolean("gui.fill-empty-slots", true)) {
            ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
            ItemMeta meta = pane.getItemMeta();
            meta.displayName(Component.empty());
            pane.setItemMeta(meta);
            for (int slot = 0; slot < 27; slot++) inventory.setItem(slot, pane);
        }
        for (String biome : BIOMES) {
            ConfigurationSection section = getConfig().getConfigurationSection("destinations." + biome);
            if (section == null || !section.getBoolean("enabled",true)) continue;
            int slot = defaultSlot(biome);
            if (slot < 0 || slot >= 27) continue;
            Material material = Material.matchMaterial(section.getString("icon", defaultIcon(biome)));
            if (material == null || !material.isItem()) material = Material.GRASS_BLOCK;
            ItemStack item = new ItemStack(material);
            ItemMeta meta = item.getItemMeta();
            Component name = format(section.getString("display-name", biome));
            String worldName = section.getString("world", "");
            boolean loaded=Bukkit.getWorld(worldName)!=null;
            List<Component> lore = new ArrayList<>();
            lore.add(format("<#B7C7E8>"+switch(biome){case "plain"->"Open grassy terrain";case "snow"->"Snow-covered terrain";case "desert"->"Sandy terrain";case "mushroom"->"Mycelium terrain";case "badlands"->"Red sand terrain";case "cherry"->"Cherry grove terrain";case "flat"->"Flat netherite practice arena";default->"Practice arena";}));
            lore.add(format(loaded?"<#91B2FF>Click to teleport":"<red>World unavailable"));
            de.minenight.allinone.MenuTooltip.apply(meta, name, lore);
            item.setItemMeta(meta);
            inventory.setItem(slot, item);
            holder.slots.put(slot, biome);
        }
        player.openInventory(inventory);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        String biome = holder.slots.get(event.getSlot());
        if (biome == null) return;
        player.closeInventory();
        startTeleport(player, biome);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder) event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        inProgress.remove(event.getPlayer().getUniqueId());
    }

    private void startTeleport(Player player, String biome) {
        if (de.minenight.tiertest.TierTestModule.locked(player)) { player.sendMessage(de.minenight.allinone.MineNightMessages.format("§cYou are in a tier test.")); return; }
        if (!inProgress.add(player.getUniqueId())) {
            reply(player, "already-searching");
            return;
        }
        ConfigurationSection section = getConfig().getConfigurationSection("destinations." + biome);
        if (section == null || !section.getBoolean("enabled", true)) {
            finish(player, "destination-disabled");
            return;
        }
        String worldName = section.getString("world", "");
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            String generatedName = GENERATED_WORLD_NAMES.get(biome);
            World generatedWorld = generatedName == null ? null : Bukkit.getWorld(generatedName);
            if (generatedWorld != null) {
                world = generatedWorld;
                worldName = generatedName;
            }
        }
        getLogger().info("RTP request: player=" + player.getName() + ", biome=" + biome + ", world=" + worldName + ", loaded=" + (world != null));
        if (world == null) {
            finish(player, "world-not-found", "{world}", worldName);
            return;
        }
        if (world.getEnvironment() != World.Environment.NORMAL) {
            finish(player, "overworld-only");
            return;
        }
        int attempts = Math.max(1, Math.min(100, getConfig().getInt("teleport.max-attempts", 48)));
        search(player, world, biome, attempts);
    }

    private void search(Player player, World world, String biome, int remaining) {
        if (!player.isOnline() || !inProgress.contains(player.getUniqueId())) return;
        if (de.minenight.tiertest.TierTestModule.locked(player)) { inProgress.remove(player.getUniqueId()); return; }
        if (remaining <= 0) {
            getLogger().warning("RTP found no safe location: player=" + player.getName() + ", biome=" + biome + ", world=" + world.getName());
            finish(player, "no-safe-location");
            return;
        }
        ConfigurationSection destination = getConfig().getConfigurationSection("destinations." + biome);
        if (destination == null) {
            finish(player, "destination-disabled");
            return;
        }
        int min = Math.max(0, destination.getInt("min-radius", getConfig().getInt("teleport.min-radius", 500)));
        int max = Math.max(min + 1, destination.getInt("max-radius", getConfig().getInt("teleport.max-radius", 5000)));
        int centerX = destination.getInt("center-x", world.getSpawnLocation().getBlockX());
        int centerZ = destination.getInt("center-z", world.getSpawnLocation().getBlockZ());
        double theta = ThreadLocalRandom.current().nextDouble(0.0, Math.PI * 2.0);
        double radius = Math.sqrt(ThreadLocalRandom.current().nextDouble((double) min * min, (double) max * max));
        int x = centerX + (int) Math.round(radius * Math.cos(theta));
        int z = centerZ + (int) Math.round(radius * Math.sin(theta));
        if (!world.getWorldBorder().isInside(new Location(world, x + 0.5, world.getSeaLevel(), z + 0.5))) {
            search(player, world, biome, remaining - 1);
            return;
        }
        try {
            world.getChunkAtAsync(x >> 4, z >> 4, getConfig().getBoolean("teleport.generate-chunks", true))
                .whenComplete((chunk, throwable) -> Bukkit.getScheduler().runTask(core(), () -> {
                    if (!player.isOnline() || !inProgress.contains(player.getUniqueId())) return;
                    if (de.minenight.tiertest.TierTestModule.locked(player)) { inProgress.remove(player.getUniqueId()); return; }
                    if (throwable != null || chunk == null) {
                        if (remaining == 1) {
                            if (throwable != null) {
                                getLogger().log(java.util.logging.Level.WARNING,
                                        "RTP could not load its final candidate chunk: player=" + player.getName() + ", world=" + world.getName() + ", chunk=" + (x >> 4) + "," + (z >> 4), throwable);
                            } else {
                                getLogger().warning("RTP returned no chunk for its final candidate: player=" + player.getName() + ", world=" + world.getName() + ", chunk=" + (x >> 4) + "," + (z >> 4));
                            }
                        }
                        search(player, world, biome, remaining - 1);
                        return;
                    }
                    int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                    Location location = new Location(world, x + 0.5, y + 1.0, z + 0.5, player.getLocation().getYaw(), player.getLocation().getPitch());
                    if (!isSafe(location)) {
                        if (remaining == 1) {
                            getLogger().warning("RTP final candidate was unsafe: player=" + player.getName() + ", biome=" + biome + ", location=" + location);
                        }
                        search(player, world, biome, remaining - 1);
                        return;
                    }
                    player.teleportAsync(location, PlayerTeleportEvent.TeleportCause.COMMAND).whenComplete((success, error) -> Bukkit.getScheduler().runTask(core(), () -> {
                        if (!player.isOnline() || !inProgress.remove(player.getUniqueId())) return;
                        if (error == null && Boolean.TRUE.equals(success)) {
                            getLogger().info("RTP succeeded: player=" + player.getName() + ", biome=" + biome + ", location=" + location);
                            reply(player, "teleported", "{destination}", destination.getString("plain-name", biomeLabel(biome)));
                        } else {
                            getLogger().warning("RTP teleport failed: player=" + player.getName()
                                    + ", biome=" + biome
                                    + ", location=" + location
                                    + ", cause=COMMAND, error=" + (error == null ? "teleport rejected or cancelled" : error));
                            reply(player, "teleport-failed");
                        }
                    }));
                }));
        } catch (Exception exception) {
            getLogger().log(java.util.logging.Level.WARNING,
                    "RTP search failed: player=" + player.getName() + ", biome=" + biome + ", world=" + world.getName(), exception);
            finish(player, "teleport-failed");
        }
    }

    public record TierPair(Location first, Location second) {}

    public boolean isSearching(UUID player) { return inProgress.contains(player); }

    public java.util.concurrent.CompletableFuture<TierPair> findTierPair(String biome,int distance,int attempts,int maxHeightDifference,java.util.function.Predicate<TierPair> available,java.util.function.BooleanSupplier valid) {
        var result=new java.util.concurrent.CompletableFuture<TierPair>();
        ConfigurationSection destination=getConfig().getConfigurationSection("destinations."+biome);
        if(destination==null||!destination.getBoolean("enabled",true)){
            result.completeExceptionally(new IllegalStateException("RTP destination disabled"));return result;
        }
        World world=Bukkit.getWorld(destination.getString("world",""));
        if(world==null)world=Bukkit.getWorld(GENERATED_WORLD_NAMES.getOrDefault(biome,""));
        if(world==null||world.getEnvironment()!=World.Environment.NORMAL){
            result.completeExceptionally(new IllegalStateException("RTP world not loaded"));return result;
        }
        var search=new TierSearch(world,destination,Math.max(1,distance),Math.max(1,attempts),Math.max(0,maxHeightDifference),available,valid,result);
        search.next();
        return result;
    }

    private final class TierSearch {
        final World world;
        final int distance, attempts, heightDifference, min, max, centerX, centerZ;
        final boolean generate;
        final java.util.function.Predicate<TierPair> available;
        final java.util.function.BooleanSupplier valid;
        final java.util.concurrent.CompletableFuture<TierPair> result;
        int tried, border, chunks, unsafe, occupied;
        TierSearch(World world,ConfigurationSection destination,int distance,int attempts,int heightDifference,
                   java.util.function.Predicate<TierPair> available,java.util.function.BooleanSupplier valid,
                   java.util.concurrent.CompletableFuture<TierPair> result){
            this.world=world;this.distance=distance;this.attempts=attempts;this.heightDifference=heightDifference;
            this.available=available;this.valid=valid;this.result=result;
            min=Math.max(0,destination.getInt("min-radius",getConfig().getInt("teleport.min-radius",500)));
            max=Math.max(min+1,destination.getInt("max-radius",getConfig().getInt("teleport.max-radius",5000)));
            centerX=destination.getInt("center-x",world.getSpawnLocation().getBlockX());
            centerZ=destination.getInt("center-z",world.getSpawnLocation().getBlockZ());
            generate=getConfig().getBoolean("teleport.generate-chunks",true);
        }
        boolean running(){
            if(result.isDone())return false;
            if(!core().isEnabled()||!valid.getAsBoolean()){result.cancel(false);return false;}
            return true;
        }
        boolean within(int x,int z){
            return world.getWorldBorder().isInside(new Location(world,x+.5,world.getSeaLevel(),z+.5));
        }
        void next(){
            if(!running())return;
            if(tried++>=attempts){
                result.completeExceptionally(new IllegalStateException("No safe tier-test location after "+attempts+" centers (border="+border+", chunks="+chunks+", terrain="+unsafe+", occupied="+occupied+")"));
                return;
            }
            var random=ThreadLocalRandom.current();
            double angle=random.nextDouble(Math.PI*2),r=Math.sqrt(random.nextDouble((double)min*min,(double)max*max));
            int x=centerX+(int)Math.round(r*Math.cos(angle)),z=centerZ+(int)Math.round(r*Math.sin(angle));
            if(!within(x,z)){border++;retry();return;}
            int[][] offsets={{distance,0},{-distance,0},{0,distance},{0,-distance}};
            var candidates=new java.util.ArrayList<int[]>();
            var loads=new java.util.LinkedHashMap<Long,java.util.concurrent.CompletableFuture<org.bukkit.Chunk>>();
            try{
                load(loads,x,z);
                for(int[] offset:offsets){
                    int bx=x+offset[0],bz=z+offset[1];
                    if(!within(bx,bz)){border++;continue;}
                    candidates.add(new int[]{bx,bz});load(loads,bx,bz);
                }
                java.util.concurrent.CompletableFuture.allOf(loads.values().toArray(java.util.concurrent.CompletableFuture[]::new)).whenComplete((ignored,error)->{
                    if(!core().isEnabled()){result.cancel(false);return;}
                    Runnable inspect=()->inspect(x,z,candidates,loads);
                    if(Bukkit.isPrimaryThread())inspect.run();else Bukkit.getScheduler().runTask(core(),inspect);
                });
            }catch(RuntimeException error){chunks++;retry();}
        }
        void load(java.util.Map<Long,java.util.concurrent.CompletableFuture<org.bukkit.Chunk>> loads,int x,int z){
            int cx=x>>4,cz=z>>4;
            loads.computeIfAbsent(key(cx,cz),unused->world.getChunkAtAsync(cx,cz,generate));
        }
        long key(int x,int z){return ((long)x<<32)|(z&0xffffffffL);}
        boolean loaded(java.util.Map<Long,java.util.concurrent.CompletableFuture<org.bukkit.Chunk>> loads,int x,int z){
            var future=loads.get(key(x>>4,z>>4));
            return future!=null&&future.isDone()&&!future.isCompletedExceptionally()&&!future.isCancelled()
                &&future.getNow(null)!=null&&world.isChunkLoaded(x>>4,z>>4);
        }
        Location surface(int x,int z){
            int y=world.getHighestBlockYAt(x,z,HeightMap.MOTION_BLOCKING_NO_LEAVES)+1;
            Location location=new Location(world,x+.5,y,z+.5);
            if(isSafe(location)&&!location.getBlock().isLiquid()&&!location.getBlock().getRelative(0,1,0).isLiquid())return location;
            return null;
        }
        void inspect(int x,int z,java.util.List<int[]> candidates,java.util.Map<Long,java.util.concurrent.CompletableFuture<org.bukkit.Chunk>> loads){
            if(!running())return;
            try{
                if(!loaded(loads,x,z)){chunks++;retry();return;}
                Location first=surface(x,z);
                if(first==null){unsafe++;retry();return;}
                java.util.Collections.shuffle(candidates);
                for(int[] point:candidates){
                    if(!loaded(loads,point[0],point[1])){chunks++;continue;}
                    Location second=surface(point[0],point[1]);
                    if(second==null||Math.abs(first.getY()-second.getY())>heightDifference){unsafe++;continue;}
                    Location a=first.clone();
                    a.setDirection(second.toVector().subtract(a.toVector()));
                    second.setDirection(a.toVector().subtract(second.toVector()));
                    TierPair pair=new TierPair(a,second);
                    if(available.test(pair)){result.complete(pair);return;}
                    occupied++;
                }
                retry();
            }catch(RuntimeException error){chunks++;retry();}
        }
        void retry(){
            if(running())Bukkit.getScheduler().runTask(core(),this::next);
        }
    }

    private boolean isSafe(Location loc) {
        World world = loc.getWorld();
        if (world == null || loc.getBlockY() <= world.getMinHeight() || loc.getBlockY() + 1 >= world.getMaxHeight()) return false;
        Block feet = loc.getBlock();
        Block head = feet.getRelative(0, 1, 0);
        Block ground = feet.getRelative(0, -1, 0);
        Material groundType = ground.getType();
        if ((!groundType.isSolid() || !groundType.isOccluding()) && !(groundType == Material.SNOW && ground.getRelative(0, -1, 0).getType().isSolid())) return false;
        if (!feet.isPassable() || !head.isPassable()) return false;
        for (Material material : List.of(Material.MAGMA_BLOCK, Material.CACTUS, Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.POWDER_SNOW)) {
            if (groundType == material || feet.getType() == material || head.getType() == material) return false;
        }
        if (world.getWorldBorder().isInside(loc) == false) return false;
        return true;
    }

    private void finish(Player player, String message, String... replacements) {
        inProgress.remove(player.getUniqueId());
        if (player.isOnline()) reply(player, message, replacements);
    }

    private void reply(CommandSender sender, String key, String... replacements) {
        String message = getConfig().getString("messages." + key, "<#6685E8>" + key);
        for (int i = 0; i + 1 < replacements.length; i += 2) message = message.replace(replacements[i], replacements[i + 1]);
        sender.sendMessage(de.minenight.allinone.MineNightMessages.format(format(message)));
    }

    private Component format(String message) {
        return mm.deserialize(message == null ? "" : message);
    }

    private static int defaultSlot(String biome) {
        return switch (biome) {
            case "plain" -> 10;
            case "snow" -> 11;
            case "desert" -> 12;
            case "mushroom" -> 14;
            case "badlands" -> 15;
            case "cherry" -> 16;
            case "flat" -> 26;
            default -> 22;
        };
    }

    private static String defaultIcon(String biome) {
        return switch (biome) {
            case "plain" -> "GRASS_BLOCK";
            case "snow" -> "SNOW_BLOCK";
            case "desert" -> "SAND";
            case "mushroom" -> "MYCELIUM";
            case "badlands" -> "RED_SAND";
            case "cherry" -> "CHERRY_SAPLING";
            case "flat" -> "NETHERITE_BLOCK";
            default -> "GRASS_BLOCK";
        };
    }

    private static String biomeLabel(String biome) {
        return switch (biome) {
            case "plain" -> "Plains";
            case "snow" -> "Snow";
            case "desert" -> "Desert";
            case "mushroom" -> "Mushroom";
            case "badlands" -> "Badlands";
            case "cherry" -> "Cherry";
            case "flat" -> "Flat";
            default -> "Plains";
        };
    }

    private static final class MenuHolder implements InventoryHolder {
        private Inventory inventory;
        private final java.util.Map<Integer, String> slots = new java.util.HashMap<>();

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
