package de.minenight.allinone;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import io.papermc.paper.event.world.WorldGameRuleChangeEvent;

public final class MineNightAllInOne extends JavaPlugin implements Listener {
    private static MineNightAllInOne instance;
    private final Map<String, MineNightModule> modules = new LinkedHashMap<>();
    private final java.util.Set<String> startedModules = new java.util.HashSet<>();
    public static MineNightAllInOne instance() { return instance; }
    public MineNightModule module(String name) { return modules.get(name); }

    @Override public void onEnable() {
        instance = this;
        getServer().getPluginManager().registerEvents(this, this);
        for (World world : getServer().getWorlds()) disableLocatorBar(world);
        register("perms", new de.minenightperms.MineNightPerms());
        register("maintenance", new MaintenanceModule());
        register("tab", new de.minenight.tab.MineNightTab());
        register("performance", new de.minenight.performance.MineNightPerformance());
        register("playeroptimizer", new de.minenight.playeroptimizer.MineNightPlayerOptimizer());
        register("totemsync", new de.minenight.totemsync.MineNightTotemSync());
        register("settings", new de.minenight.settings.MineNightSettings());
        register("moderation", new de.minenight.moderation.MineNightModeration());
        register("utility", new de.minenight.utility.MineNightUtility());
        register("tpa", new de.minenight.tpa.MineNightTPA());
        register("rtp", new de.minenight.rtp.MineNightRTP());
        register("void", new de.minenight.voidworld.MineNightVoid());
        register("spawn", new de.minenight.pracspawn.MineNightPracticeSpawn());
        register("rtpqueue", new de.minenight.rtpqueue.MineNightRTPQueue());
        register("kits", new KitModule());
        register("stafftools", new StaffToolsModule());
        register("restart", new RestartModule());
        register("screenshare", new ScreenshareModule());
        register("tiertest", new de.minenight.tiertest.TierTestModule());
        register("events", new de.minenight.events.MineNightEvents());
        if (getServer().getPluginManager().isPluginEnabled("WorldEdit") ||
                getServer().getPluginManager().isPluginEnabled("FastAsyncWorldEdit")) {
            try {
                register("schematic", new SchematicModule());
            } catch (LinkageError error) {
                getLogger().warning("Schematic support could not initialize: " + error.getMessage());
            }
        } else {
            getLogger().warning("WorldEdit or FAWE is not installed. Schematic commands are unavailable; other MineNight modules will still start.");
            var schematicCommand = getCommand("mnschematic");
            if (schematicCommand != null) schematicCommand.setExecutor((sender, command, label, args) -> {
                sender.sendMessage(de.minenight.allinone.MineNightMessages.format("§cSchematic support requires WorldEdit or FastAsyncWorldEdit."));
                return true;
            });
        }
        for (Map.Entry<String, MineNightModule> entry : modules.entrySet()) {
            try {
                entry.getValue().onEnable();
                startedModules.add(entry.getKey());
                if (entry.getKey().equals("tab")) getCommand("mntab").setExecutor(entry.getValue());
                if (entry.getKey().equals("performance")) {
                    getCommand("mnperf").setExecutor(entry.getValue());
                }
                getLogger().info("Enabled module: " + entry.getKey());
            } catch (Exception error) {
                getLogger().severe("Failed to initialize module " + entry.getKey());
                error.printStackTrace();
            }
        }
        MineNightVoteListener voting = new MineNightVoteListener(this);
        voting.register();
        MineNightTabCompleter suggestions = new MineNightTabCompleter();
        for (String name : java.util.List.of("tpa", "tpahere", "tpaccept", "tpadecline", "prac", "spawn", "mnspawn", "mntab", "mnperf", "rtpq", "settings", "back", "announcement")) {
            var registered = getCommand(name);
            if (registered != null) registered.setTabCompleter(suggestions);
        }
        configureCommandMessages();
    }
    private void disableLocatorBar(World world) {
        if (!Boolean.FALSE.equals(world.getGameRuleValue(GameRules.LOCATOR_BAR))) {
            world.setGameRule(GameRules.LOCATOR_BAR, false);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onWorldLoad(WorldLoadEvent event) {
        disableLocatorBar(event.getWorld());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLocatorRuleChange(WorldGameRuleChangeEvent event) {
        if (GameRules.LOCATOR_BAR.equals(event.getGameRule())) event.setValue("false");
    }

    private void configureCommandMessages(){
        for(String name:getDescription().getCommands().keySet()){
            var command=getCommand(name);
            if(command==null)continue;
            command.setPermissionMessage(MineNightMessages.legacy("You do not have permission."));
            var executor=command.getExecutor();
            command.setTabCompleter(MineNightCommandSuggestions.preserve(command.getTabCompleter(),executor));
            command.setExecutor((sender,registered,label,args)->{
                if(!executor.onCommand(sender,registered,label,args)){
                    String usage=registered.getUsage();
                    if(usage!=null&&!usage.isBlank())for(String line:usage.replace("<command>",label).split("\\R")){
                        if(!line.isBlank())sender.sendMessage(MineNightMessages.format(line.startsWith("/")?"Usage: "+line:line));
                    }
                }
                return true;
            });
        }
    }
    public void publishMineNightAlert(String engine, java.util.UUID target, String check, String message, int vl, boolean eligible) {
        MineNightModule module = modules.get("stafftools");
        if (module instanceof StaffToolsModule staff) staff.queueAlert(engine, target, check, message, vl, eligible);
    }

    public void punishMineNightCheating(java.util.UUID target, String engine, String check) {
        if (!org.bukkit.Bukkit.isPrimaryThread()) {
            org.bukkit.Bukkit.getScheduler().runTask(this, () -> punishMineNightCheating(target, engine, check));
            return;
        }
        MineNightModule module = modules.get("moderation");
        if (module instanceof de.minenight.moderation.MineNightModeration moderation) moderation.banDetectedCheating(target, engine, check);
    }

    private void register(String key, MineNightModule module) {
        module.bind(this, key);
        modules.put(key, module);
    }
    @Override public void onDisable() {
        var keys = new java.util.ArrayList<>(modules.keySet());
        java.util.Collections.reverse(keys);
        for (String key : keys) {
            if (!startedModules.contains(key)) continue;
            try { modules.get(key).onDisable(); } catch (Exception error) { error.printStackTrace(); }
        }
        startedModules.clear();
        modules.clear();
        instance = null;
    }
    @Override public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        return new de.minenight.voidworld.MineNightVoid().getDefaultWorldGenerator(worldName, id);
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        sender.sendMessage(de.minenight.allinone.MineNightMessages.format("Unknown MineNight command configuration."));
        return true;
    }
}
