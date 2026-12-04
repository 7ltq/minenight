package de.minenight.allinone;

import de.minenightperms.MineNightPerms;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.server.ServerListPingEvent;

public final class MaintenanceModule extends MineNightModule implements Listener {
    private static final Set<String> STAFF = Set.of("helper","srhelper","seniorhelper","mod","moderator","srmod","seniormod","seniormoderator","admin","administrator","sradmin","senioradmin","senioradministrator","manager","srmanager","seniormanager","dev","developer","owner");
    private static final Set<String> CONTROL = Set.of("admin","administrator","sradmin","senioradmin","senioradministrator","manager","srmanager","seniormanager","dev","developer","owner");
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final Component NOTICE = MINI.deserialize(
        "<bold><gradient:#4B63C4:#91B2FF>MINENIGHT</gradient></bold><newline><newline>"
        + "<#F5BB65><bold>MAINTENANCE MODE</bold></#F5BB65><newline><newline>"
        + "<#DCE5F5>The server is currently under maintenance.</#DCE5F5><newline>"
        + "<#9AA8C0>We are working on improvements.</#9AA8C0><newline>"
        + "<#9AA8C0>Please try again later.</#9AA8C0><newline><newline>"
        + "<#91B2FF>minenight.de</#91B2FF>");
    private static final Component MAINTENANCE_MOTD = MINI.deserialize(
        "<bold><gradient:#4B63C4:#91B2FF>MINENIGHT</gradient></bold> <#64748B>•</#64748B> <#F5BB65><bold>MAINTENANCE</bold></#F5BB65>"
        + "<newline><#A7B5D0>Currently offline for improvements.</#A7B5D0>");
    private volatile boolean enabled;
    public boolean isMaintenanceActive() { return enabled; }
    public Component maintenanceMotd() { return MAINTENANCE_MOTD; }
    private String role(UUID id) {
        var perms = MineNightPerms.getInstance();
        if (perms == null || perms.getPlayerDataManager() == null) return "";
        String name = perms.getPlayerDataManager().getPlayerData(id).getAdministrativeGroupName();
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
    }
    private boolean staff(Player player) { return STAFF.contains(role(player.getUniqueId())); }
    private boolean control(CommandSender sender) {
        return sender instanceof Player p ? CONTROL.contains(role(p.getUniqueId())) : sender instanceof org.bukkit.command.ConsoleCommandSender || sender instanceof org.bukkit.command.RemoteConsoleCommandSender;
    }
    @Override public void onEnable() {
        saveDefaultConfig();
        enabled = getConfig().getBoolean("enabled", false);
        var command = java.util.Objects.requireNonNull(getCommand("maintenance"));
        command.setExecutor(this);
        command.setTabCompleter(this);
        getServer().getPluginManager().registerEvents(this, core());
        if (enabled) getServer().getScheduler().runTask(core(), this::kickNonStaff);
    }
    private void kickNonStaff() {
        for (Player p : List.copyOf(getServer().getOnlinePlayers())) {
            if (!staff(p)) p.kick(NOTICE);
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void login(AsyncPlayerPreLoginEvent event) {
        if (enabled && !STAFF.contains(role(event.getUniqueId())) && event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED)
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, NOTICE);
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void join(PlayerJoinEvent event) {
        if (enabled && !staff(event.getPlayer())) event.getPlayer().kick(NOTICE);
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void ping(ServerListPingEvent event) {
        if (enabled) event.motd(MAINTENANCE_MOTD);
    }
    @EventHandler
    public void commands(PlayerCommandSendEvent event) {
        if (!control(event.getPlayer())) event.getCommands().removeIf(name -> {
            String cmd = name.substring(name.lastIndexOf(':') + 1);
            return cmd.equalsIgnoreCase("maintenance") || cmd.equalsIgnoreCase("maintenece") || cmd.equalsIgnoreCase("maintence");
        });
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!control(sender)) { sender.sendMessage(MineNightMessages.format("You do not have permission.")); return true; }
        if (args.length != 1 || !(args[0].equalsIgnoreCase("on") || args[0].equalsIgnoreCase("off"))) {
            sender.sendMessage(MineNightMessages.format("Maintenance is " + (enabled ? "enabled" : "disabled") + ". Usage: /maintenance on|off"));
            return true;
        }
        boolean next = args[0].equalsIgnoreCase("on");
        getConfig().set("enabled", next);
        try { saveConfig(); } catch (RuntimeException error) {
            getConfig().set("enabled", enabled);
            sender.sendMessage(MineNightMessages.format("Could not save maintenance state."));
            getLogger().log(java.util.logging.Level.SEVERE, "Maintenance state not saved", error);
            return true;
        }
        enabled = next;
        sender.sendMessage(MineNightMessages.format("Maintenance " + (enabled ? "enabled." : "disabled.")));
        if (enabled) kickNonStaff();
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!control(sender) || args.length != 1) return List.of();
        return List.of("on","off").stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }
}
