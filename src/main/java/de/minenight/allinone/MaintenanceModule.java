package de.minenight.allinone;

import de.minenightperms.MineNightPerms;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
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
    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final Component NOTICE = MINI.deserialize(
        "<bold><gradient:#4B63C4:#91B2FF>MINENIGHT</gradient></bold><newline><newline>"
        + "<#F5BB65><bold>MAINTENANCE MODE</bold></#F5BB65><newline><newline>"
        + "<#DCE5F5>The server is currently under maintenance.</#DCE5F5><newline>"
        + "<#9AA8C0>We are working on improvements.</#9AA8C0>");
    private static final Component MOTD_TITLE = MINI.deserialize(
        "<bold><gradient:#4B63C4:#91B2FF>MINENIGHT</gradient></bold> <#64748B>•</#64748B> <#F5BB65><bold>MAINTENANCE</bold></#F5BB65>");
    private static final String USAGE = "/maintenance on [HH:mm|30m|2h|yyyy-MM-dd HH:mm] | off | until <time|unknown> | allow <player> | deny <player> | list | status";
    private record State(boolean enabled, long until, Map<UUID,String> exemptions) {
        State { exemptions = Map.copyOf(exemptions); }
    }
    private volatile State state = new State(false, 0, Map.of());

    public boolean isMaintenanceActive() { return state.enabled(); }
    private String estimate(State s) {
        if (s.until() <= 0) return "End time not announced.";
        String date = DISPLAY.format(Instant.ofEpochMilli(s.until()).atZone(ZONE));
        return s.until() <= System.currentTimeMillis() ? "End time being updated." : "Expected end: " + date + " CET/CEST";
    }
    public Component maintenanceMotd() {
        State s = state;
        return MOTD_TITLE.append(Component.newline()).append(Component.text(estimate(s), TextColor.color(0xA7B5D0)));
    }
    private Component notice(State s) {
        return NOTICE.append(Component.newline())
                .append(Component.text(estimate(s), TextColor.color(0xF5BB65)))
                .append(MINI.deserialize("<newline><#9AA8C0>Please try again later.</#9AA8C0><newline><newline><#91B2FF>minenight.de</#91B2FF>"));
    }
    private String role(UUID id) {
        var perms = MineNightPerms.getInstance();
        if (perms == null || perms.getPlayerDataManager() == null) return "";
        String name = perms.getPlayerDataManager().getPlayerData(id).getAdministrativeGroupName();
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
    }
    private boolean allowed(UUID id, State s) { return s.exemptions().containsKey(id) || STAFF.contains(role(id)); }
    private boolean control(CommandSender sender) {
        return sender instanceof Player p ? CONTROL.contains(role(p.getUniqueId())) : sender instanceof org.bukkit.command.ConsoleCommandSender || sender instanceof org.bukkit.command.RemoteConsoleCommandSender;
    }
    @Override public void onEnable() {
        saveDefaultConfig();
        Map<UUID,String> entries = new LinkedHashMap<>();
        var section = getConfig().getConfigurationSection("exemptions");
        if (section != null) for (String key : section.getKeys(false)) {
            try { entries.put(UUID.fromString(key), section.getString(key, key)); }
            catch (IllegalArgumentException ex) { getLogger().warning("Invalid maintenance exemption UUID: " + key); }
        }
        state = new State(getConfig().getBoolean("enabled", false), getConfig().getLong("expected-end", 0), entries);
        var command = Objects.requireNonNull(getCommand("maintenance"));
        command.setExecutor(this);
        command.setTabCompleter(this);
        getServer().getPluginManager().registerEvents(this, core());
        if (state.enabled()) getServer().getScheduler().runTask(core(), this::kickNonStaff);
    }
    private void write(State s) {
        getConfig().set("enabled", s.enabled());
        getConfig().set("expected-end", s.until());
        getConfig().set("exemptions", null);
        s.exemptions().forEach((id, name) -> getConfig().set("exemptions." + id, name));
    }
    private boolean persist(CommandSender sender, State next) {
        State previous = state;
        write(next);
        try { saveConfig(); }
        catch (RuntimeException error) {
            write(previous);
            reply(sender, "Could not save maintenance state.");
            getLogger().log(java.util.logging.Level.SEVERE, "Maintenance state not saved", error);
            return false;
        }
        state = next;
        return true;
    }
    private void kickNonStaff() {
        State s = state;
        if (!s.enabled()) return;
        for (Player p : List.copyOf(getServer().getOnlinePlayers())) {
            if (!allowed(p.getUniqueId(), s)) p.kick(notice(s));
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void login(AsyncPlayerPreLoginEvent event) {
        State s = state;
        if (s.enabled() && !allowed(event.getUniqueId(), s) && event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED)
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, notice(s));
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void join(PlayerJoinEvent event) {
        State s = state;
        if (s.enabled() && !allowed(event.getPlayer().getUniqueId(), s)) event.getPlayer().kick(notice(s));
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void ping(ServerListPingEvent event) {
        if (state.enabled()) event.motd(maintenanceMotd());
    }
    @EventHandler
    public void commands(PlayerCommandSendEvent event) {
        if (!control(event.getPlayer())) event.getCommands().removeIf(name -> {
            String cmd = name.substring(name.lastIndexOf(':') + 1);
            return cmd.equalsIgnoreCase("maintenance") || cmd.equalsIgnoreCase("maintenece") || cmd.equalsIgnoreCase("maintence");
        });
    }
    private static void reply(CommandSender sender, String message) { sender.sendMessage(MineNightMessages.format(message)); }
    private static long parseEnd(String input) {
        String value = input.strip().toLowerCase(Locale.ROOT);
        if (value.equals("unknown")) return 0;
        ZonedDateTime now = ZonedDateTime.now(ZONE);
        ZonedDateTime end;
        if (value.matches("[1-9][0-9]{0,5}[mh]")) {
            long amount = Long.parseLong(value.substring(0, value.length() - 1));
            end = value.endsWith("m") ? now.plusMinutes(amount) : now.plusHours(amount);
        } else if (value.matches("[0-9]{2}:[0-9]{2}")) {
            LocalTime time = LocalTime.parse(value);
            end = now.toLocalDate().atTime(time).atZone(ZONE);
            if (!end.isAfter(now)) end = now.toLocalDate().plusDays(1).atTime(time).atZone(ZONE);
        } else {
            end = LocalDateTime.parse(value.replace(' ', 'T')).atZone(ZONE);
        }
        if (!end.isAfter(now)) throw new IllegalArgumentException("Expected end must be in the future");
        return end.toInstant().toEpochMilli();
    }
    private record Target(UUID id, String name) {}
    private Target target(String input, State s) {
        Player online = getServer().getPlayerExact(input);
        if (online != null) return new Target(online.getUniqueId(), online.getName());
        for (var entry : s.exemptions().entrySet()) if (entry.getValue().equalsIgnoreCase(input)) return new Target(entry.getKey(), entry.getValue());
        try { UUID id = UUID.fromString(input); return new Target(id, s.exemptions().getOrDefault(id, id.toString())); }
        catch (IllegalArgumentException ignored) {}
        for (var player : getServer().getOfflinePlayers()) {
            if (input.equalsIgnoreCase(player.getName())) return new Target(player.getUniqueId(), player.getName());
        }
        return null;
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!control(sender)) { reply(sender, "You do not have permission."); return true; }
        State s = state;
        String action = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "status" -> {
                if (args.length != 1 && args.length != 0) { reply(sender, "Usage: " + USAGE); return true; }
                reply(sender, "Maintenance is " + (s.enabled() ? "enabled. " + estimate(s) : "disabled.") + " Exemptions: " + s.exemptions().size());
            }
            case "on", "until" -> {
                if (action.equals("until") && args.length < 2) { reply(sender, "Usage: /maintenance until <time|unknown>"); return true; }
                try {
                    long end = args.length == 1 ? 0 : parseEnd(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                    State next = new State(action.equals("on") || s.enabled(), end, s.exemptions());
                    if (persist(sender, next)) {
                        reply(sender, (action.equals("on") ? "Maintenance enabled. " : "Expected end updated. ") + estimate(next));
                        if (next.enabled()) kickNonStaff();
                    }
                } catch (DateTimeException | IllegalArgumentException ex) {
                    reply(sender, "Invalid end time. Use HH:mm, 30m, 2h, yyyy-MM-dd HH:mm, or unknown.");
                }
            }
            case "off" -> {
                if (args.length != 1) { reply(sender, "Usage: /maintenance off"); return true; }
                if (persist(sender, new State(false, 0, s.exemptions()))) reply(sender, "Maintenance disabled.");
            }
            case "allow", "deny", "add", "remove" -> {
                if (args.length != 2) { reply(sender, "Usage: /maintenance " + action + " <player>"); return true; }
                Target t = target(args[1], s);
                if (t == null) { reply(sender, "Player not known to this server. Use their verified UUID."); return true; }
                boolean add = action.equals("allow") || action.equals("add");
                Map<UUID,String> entries = new LinkedHashMap<>(s.exemptions());
                if (add) entries.put(t.id(), t.name());
                else if (entries.remove(t.id()) == null) { reply(sender, t.name() + " has no maintenance exemption."); return true; }
                if (persist(sender, new State(s.enabled(), s.until(), entries))) {
                    reply(sender, t.name() + (add ? " can now join during maintenance." : " no longer has a maintenance exemption."));
                    if (!add) kickNonStaff();
                }
            }
            case "list" -> {
                if (args.length != 1) { reply(sender, "Usage: /maintenance list"); return true; }
                reply(sender, "Maintenance exemptions: " + (s.exemptions().isEmpty() ? "none" : String.join(", ", new TreeSet<>(s.exemptions().values()))));
            }
            default -> reply(sender, "Usage: " + USAGE);
        }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!control(sender)) return List.of();
        Collection<String> options = List.of();
        if (args.length == 1) options = List.of("on","off","until","allow","deny","list","status");
        else if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "on", "until" -> options = List.of("30m","1h","2h","unknown");
                case "allow", "add" -> options = getServer().getOnlinePlayers().stream().map(Player::getName).toList();
                case "deny", "remove" -> options = state.exemptions().values();
            }
        }
        if (args.length == 0) return List.of();
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix)).distinct().sorted().toList();
    }
}
