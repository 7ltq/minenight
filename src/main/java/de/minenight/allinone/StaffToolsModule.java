package de.minenight.allinone;

import de.minenightperms.MineNightPerms;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class StaffToolsModule extends MineNightModule implements Listener {
    private static final String PREFIX = "§8[§9MineNight§8] §7";
    private record AlertKey(String engine, UUID target, String check) {}
    private record Alert(String engine, UUID target, String check, String message, int vl, boolean eligible) {}
    private record PendingAlert(String message, int count) {}
    private final java.util.concurrent.ArrayBlockingQueue<Alert> alerts = new java.util.concurrent.ArrayBlockingQueue<>(2048);
    private final Map<AlertKey, PendingAlert> pending = new HashMap<>();
    private final Map<AlertKey, Long> lastSent = new HashMap<>();
    private org.bukkit.scheduler.BukkitTask alertTask;
    private final SuspicionHistory suspicion=new SuspicionHistory();
    private final Set<UUID> staffMode = new HashSet<>();
    private final Set<UUID> vanished = new HashSet<>();
    private final Map<UUID, FlightState> previousFlightStates = new HashMap<>();

    private static final class FlightState {
        final boolean allowFlight;
        final boolean flying;

        FlightState(Player player) {
            this.allowFlight = player.getAllowFlight();
            this.flying = player.isFlying();
        }
    }

    @Override public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, core());
        alertTask = Bukkit.getScheduler().runTaskTimer(core(), this::flushAlerts, 20L, 20L);
        if (getCommand("staffmode") != null) getCommand("staffmode").setExecutor(this);
        if (getCommand("vanish") != null) getCommand("vanish").setExecutor(this);
        if(getCommand("sus")!=null){getCommand("sus").setExecutor(this);getCommand("sus").setTabCompleter(this);}
    }

    @Override public void onDisable() {
        for (UUID id : new HashSet<>(vanished)) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                for (Player viewer : Bukkit.getOnlinePlayers()) setVanishedVisibility(viewer, player, false);
                restoreFlight(player);
            }
        }
        if (alertTask != null) alertTask.cancel();
        for(Player p:Bukkit.getOnlinePlayers())if(p.getOpenInventory().getTopInventory().getHolder() instanceof SusMenu)p.closeInventory();
        suspicion.clear();
        alerts.clear();
        pending.clear();
        lastSent.clear();
        staffMode.clear();
        vanished.clear();
        previousFlightStates.clear();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player staff)) {
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("This command requires a player."));
            return true;
        }
        switch (command.getName()) {
            case "sus" -> {
                if(!staff.hasPermission("minenight.staff.mode")){staff.sendMessage(de.minenight.allinone.MineNightMessages.format(PREFIX+"No permission."));return true;}
                if(args.length==0)openSus(staff,0);
                else if(args.length==1){
                    Player target=Bukkit.getPlayerExact(args[0]);
                    if(target==null)staff.sendMessage(de.minenight.allinone.MineNightMessages.format(PREFIX+"Player is not online."));
                    else openSusDetail(staff,target.getUniqueId(),0,0);
                }else staff.sendMessage(de.minenight.allinone.MineNightMessages.format(PREFIX+"Usage: /sus [player]"));
            }
            case "staffmode" -> {
                if (!staff.hasPermission("minenight.staff.mode")) {
                    staffMode.remove(staff.getUniqueId());
                    staff.sendMessage(de.minenight.allinone.MineNightMessages.format(PREFIX + "No permission."));
                    return true;
                }
                if (args.length != 0) {
                    staff.sendMessage(de.minenight.allinone.MineNightMessages.format(PREFIX + "Usage: /staffmode"));
                    return true;
                }
                boolean enabled = staffMode.add(staff.getUniqueId());
                if (!enabled) staffMode.remove(staff.getUniqueId());
                staff.sendMessage(de.minenight.allinone.MineNightMessages.format(PREFIX + (enabled ? "Staff mode enabled." : "Staff mode disabled.")));
            }
            case "vanish" -> {
                if (!staff.hasPermission("minenight.staff.vanish")) {
                    staff.sendMessage(de.minenight.allinone.MineNightMessages.format(PREFIX + "No permission."));
                    return true;
                }
                if (args.length > 0) {
                    staff.sendMessage(de.minenight.allinone.MineNightMessages.format(PREFIX + "Usage: /vanish"));
                    return true;
                }
                UUID id = staff.getUniqueId();
                boolean nowVanished = vanished.add(id);
                if (nowVanished) {
                    previousFlightStates.put(id, new FlightState(staff));
                    staff.setAllowFlight(true);
                    staff.setFlying(true);
                    staff.setFallDistance(0.0f);
                } else {
                    vanished.remove(id);
                }
                // Vanished players are visible only to server operators, regardless
                // of the separate seevanish permission node.
                for (Player viewer : Bukkit.getOnlinePlayers()) {
                    if (viewer.equals(staff)) continue;
                    setVanishedVisibility(viewer, staff, nowVanished && !viewer.isOp());
                }
                if (!nowVanished) restoreFlight(staff);
                staff.sendMessage(de.minenight.allinone.MineNightMessages.format(PREFIX + (nowVanished ? "Vanish enabled. Flight enabled; only operators can see you." : "Vanish disabled.")));
            }
            default -> { return false; }
        }
        return true;
    }

    private void setVanishedVisibility(Player viewer, Player target, boolean hide) {
        if (hide) {
            viewer.hidePlayer(core(), target);
            for (Entity passenger : target.getPassengers()) {
                viewer.hideEntity(core(), passenger);
            }
            setNameTagVisible(viewer, target, false);
        } else {
            viewer.showPlayer(core(), target);
            for (Entity passenger : target.getPassengers()) {
                viewer.showEntity(core(), passenger);
            }
            setNameTagVisible(viewer, target, true);
        }
    }

    private void setNameTagVisible(Player viewer, Player target, boolean visible) {
        MineNightModule module = core().module("perms");
        if (module instanceof MineNightPerms perms) {
            perms.setNameTagVisible(viewer, target.getUniqueId(), visible);
        }
    }

    public void queueAlert(String engine, UUID target, String check, String message, int vl, boolean eligible) {
        if (engine == null || target == null || check == null || message == null || message.length() > 16384) return;
        alerts.offer(new Alert(engine, target, check, message, vl, eligible));
    }

    private void flushAlerts() {
        long wallTime=System.currentTimeMillis();
        suspicion.prune(wallTime);
        Alert alert;
        for (int drained = 0; drained < 2048 && (alert = alerts.poll()) != null; drained++) {
            if (core().module("moderation") instanceof de.minenight.moderation.MineNightModeration moderation) {
                moderation.evaluateFlag(alert.target, alert.engine, alert.check, alert.vl, alert.eligible);
            }
            if(Bukkit.getPlayer(alert.target)!=null)suspicion.record(alert.target,alert.engine,alert.check,alert.vl,alert.eligible,wallTime);
            AlertKey key = new AlertKey(alert.engine, alert.target, alert.check);
            if (pending.size() >= 2048 && !pending.containsKey(key)) continue;
            PendingAlert old = pending.get(key);
            pending.put(key, new PendingAlert(alert.message, old == null ? 1 : old.count + 1));
        }
        long now = System.nanoTime();
        lastSent.entrySet().removeIf(e -> now - e.getValue() >= 60_000_000_000L);
        var viewers = Bukkit.getOnlinePlayers().stream().filter(this::isStaffMode).toList();
        if (viewers.isEmpty()) {
            pending.clear();
            lastSent.clear();
            return;
        }
        int budget = 20;
        var iterator = pending.entrySet().iterator();
        while (iterator.hasNext() && budget > 0) {
            var entry = iterator.next();
            Long last = lastSent.get(entry.getKey());
            if (last != null && now - last < 3_000_000_000L) continue;
            PendingAlert value = entry.getValue();
            net.kyori.adventure.text.Component message;
            try {
                message = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(value.message);
            } catch (RuntimeException ex) {
                iterator.remove();
                continue;
            }
            if (value.count > 1) message = message.append(net.kyori.adventure.text.Component.text(" (+" + (value.count - 1) + " flags)", net.kyori.adventure.text.format.NamedTextColor.GRAY));
            for (Player viewer : viewers) viewer.sendMessage(de.minenight.allinone.MineNightMessages.format(message));
            lastSent.put(entry.getKey(), now);
            iterator.remove();
            budget--;
        }
    }

    private static String age(long time,long now){return time==0?"None":Math.max(0,(now-time)/1000)+"s ago";}
    private static org.bukkit.inventory.ItemStack susIcon(org.bukkit.Material material,String title,net.kyori.adventure.text.format.NamedTextColor color,String... lines){
        return SusMenu.icon(material,title,color,java.util.List.of(lines));
    }
    private void openSus(Player viewer,int requested){
        if(!viewer.hasPermission("minenight.staff.mode"))return;
        long now=System.currentTimeMillis();
        var list=Bukkit.getOnlinePlayers().stream().filter(p->!p.hasPermission("minenight.staff.mode"))
            .map(p->suspicion.entry(p.getUniqueId(),now)).filter(suspicion::suspicious)
            .sorted(java.util.Comparator.comparingInt(SuspicionHistory.Entry::score).reversed().thenComparing(java.util.Comparator.comparingLong(SuspicionHistory.Entry::last).reversed()).thenComparing(SuspicionHistory.Entry::player)).toList();
        int last=Math.max(0,(list.size()-1)/45),page=Math.max(0,Math.min(last,requested));
        SusMenu menu=new SusMenu(viewer,54,"Suspects");
        var gray=net.kyori.adventure.text.format.NamedTextColor.GRAY;
        var blue=net.kyori.adventure.text.format.NamedTextColor.AQUA;
        for(int i=45;i<54;i++)menu.put(i,susIcon(org.bukkit.Material.GRAY_STAINED_GLASS_PANE," ",gray),null);
        for(int i=page*45;i<Math.min(list.size(),(page+1)*45);i++){
            var e=list.get(i);Player target=Bukkit.getPlayer(e.player());if(target==null)continue;
            var color=e.reliable()>=6?net.kyori.adventure.text.format.NamedTextColor.RED:net.kyori.adventure.text.format.NamedTextColor.YELLOW;
            var lore=new java.util.ArrayList<String>();
            lore.add(e.reliable()>=6?"High priority":"Needs review");
            lore.add("Flags: "+e.windows()+" · Non-experimental: "+e.reliable());
            lore.add("Last flag: "+age(e.last(),now));
            for(var check:e.checks().stream().limit(2).toList())lore.add(check.engine()+" · "+check.check()+" · VL "+check.peak());
            lore.add("Click to review");
            var head=SusMenu.icon(org.bukkit.Material.NAME_TAG,target.getName(),color,lore);
            menu.put(i-page*45,head,p->openSusDetail(p,e.player(),page,0));
        }
        if(list.isEmpty())menu.put(22,susIcon(org.bukkit.Material.LIME_STAINED_GLASS_PANE,"No suspects",net.kyori.adventure.text.format.NamedTextColor.GREEN,"No online players meet the recent flag criteria."),null);
        if(page>0)menu.put(45,susIcon(org.bukkit.Material.ARROW,"Previous",blue),p->openSus(p,page-1));
        menu.put(49,susIcon(org.bukkit.Material.CLOCK,"Refresh",blue,"Suspects: "+list.size(),"Page "+(page+1)+"/"+(last+1),"Last 10 minutes · local engine alerts"),p->openSus(p,page));
        if(page<last)menu.put(53,susIcon(org.bukkit.Material.ARROW,"Next",blue),p->openSus(p,page+1));
        viewer.openInventory(menu.inventory);
    }
    private void openSusDetail(Player viewer,UUID target,int listPage,int requested){
        if(!viewer.hasPermission("minenight.staff.mode"))return;
        long now=System.currentTimeMillis();var entry=suspicion.entry(target,now);
        Player player=Bukkit.getPlayer(target);
        String name=player==null?java.util.Optional.ofNullable(Bukkit.getOfflinePlayer(target).getName()).orElse("Offline"):player.getName();
        int last=Math.max(0,(entry.checks().size()-1)/45),page=Math.max(0,Math.min(last,requested));
        SusMenu menu=new SusMenu(viewer,54,name);
        var blue=net.kyori.adventure.text.format.NamedTextColor.AQUA;
        var gray=net.kyori.adventure.text.format.NamedTextColor.GRAY;
        for(int i=45;i<54;i++)menu.put(i,susIcon(org.bukkit.Material.GRAY_STAINED_GLASS_PANE," ",gray),null);
        for(int i=page*45;i<Math.min(entry.checks().size(),(page+1)*45);i++){
            var check=entry.checks().get(i);
            menu.put(i-page*45,susIcon(org.bukkit.Material.PAPER,check.engine()+" · "+check.check(),blue,"Flag samples: "+check.flags(),"Non-experimental samples: "+check.reliable(),"Peak VL: "+check.peak(),"Last: "+age(check.last(),now)),null);
        }
        if(entry.checks().isEmpty())menu.put(22,susIcon(org.bukkit.Material.LIME_DYE,"No recent flags",net.kyori.adventure.text.format.NamedTextColor.GREEN),null);
        menu.put(45,susIcon(org.bukkit.Material.ARROW,"Back to suspects",blue),p->openSus(p,listPage));
        if(page>0)menu.put(46,susIcon(org.bukkit.Material.ARROW,"Previous checks",blue),p->openSusDetail(p,target,listPage,page-1));
        menu.put(49,susIcon(org.bukkit.Material.CLOCK,"Refresh",blue,"Suspicion score: "+entry.score(),"Online: "+(player!=null),"Ping: "+(player==null?"—":player.getPing()+" ms"),"Review context before acting."),p->openSusDetail(p,target,listPage,page));
        if(page<last)menu.put(53,susIcon(org.bukkit.Material.ARROW,"Next checks",blue),p->openSusDetail(p,target,listPage,page+1));
        viewer.openInventory(menu.inventory);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void susClick(org.bukkit.event.inventory.InventoryClickEvent event){
        if(!(event.getView().getTopInventory().getHolder() instanceof SusMenu menu))return;
        event.setCancelled(true);
        if(!(event.getWhoClicked() instanceof Player p)||!p.getUniqueId().equals(menu.viewer)||!p.hasPermission("minenight.staff.mode"))return;
        var action=menu.actions.get(event.getRawSlot());
        if(action!=null)Bukkit.getScheduler().runTask(core(),()->{if(p.isOnline()&&p.hasPermission("minenight.staff.mode")&&p.getOpenInventory().getTopInventory()==menu.inventory)action.accept(p);});
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void susDrag(org.bukkit.event.inventory.InventoryDragEvent event){
        if(event.getView().getTopInventory().getHolder() instanceof SusMenu)event.setCancelled(true);
    }

    public boolean isStaffMode(Player player) {
        return player.hasPermission("minenight.staff.mode") && staffMode.contains(player.getUniqueId());
    }

    public boolean isVanished(UUID playerId) {
        return vanished.contains(playerId);
    }

    private void restoreFlight(Player player) {
        FlightState previous = previousFlightStates.remove(player.getUniqueId());
        if (previous == null) return;

        // Do not strip flight granted by Creative/Spectator mode while the player
        // was vanished. In Survival/Adventure, restore the exact prior state.
        boolean creativeFlight = player.getGameMode() == GameMode.CREATIVE
            || player.getGameMode() == GameMode.SPECTATOR;
        if (creativeFlight) {
            player.setAllowFlight(true);
            if (previous.flying) player.setFlying(true);
            return;
        }
        player.setFlying(false);
        player.setAllowFlight(previous.allowFlight);
        if (previous.allowFlight && previous.flying) player.setFlying(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player viewer = event.getPlayer();
        for (UUID id : vanished) {
            Player hidden = Bukkit.getPlayer(id);
            if (hidden != null) {
                setVanishedVisibility(viewer, hidden, !viewer.isOp());
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        staffMode.remove(id);
        pending.keySet().removeIf(key -> key.target.equals(id));
        lastSent.keySet().removeIf(key -> key.target.equals(id));
        if (core().module("moderation") instanceof de.minenight.moderation.MineNightModeration moderation) moderation.clearAntiCheatFlags(id);
        if (vanished.remove(id)) {
            event.quitMessage(null);
            restoreFlight(event.getPlayer());
        } else {
            previousFlightStates.remove(id);
        }
    }

    @Override public java.util.List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if(command.getName().equals("sus")&&args.length==1&&sender.hasPermission("minenight.staff.mode"))return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(n->n.toLowerCase(java.util.Locale.ROOT).startsWith(args[0].toLowerCase(java.util.Locale.ROOT))).sorted().toList();
        return java.util.List.of();
    }
}
