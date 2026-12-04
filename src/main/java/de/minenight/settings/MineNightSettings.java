package de.minenight.settings;

import de.minenight.allinone.MineNightModule;
import de.minenight.allinone.MenuTooltip;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.Set;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class MineNightSettings extends MineNightModule implements Listener {
    private final Map<UUID, Preferences> preferences = new ConcurrentHashMap<>();
    private final Set<UUID> nightVision = ConcurrentHashMap.newKeySet();
    private final MiniMessage mini = MiniMessage.miniMessage();
    private File dataFile;
    private YamlConfiguration data;

    public enum WorldTime {
        SERVER(-1), DAY(6000), SUNSET(12000), NIGHT(18000), SUNRISE(0);
        final long ticks;
        WorldTime(long ticks) { this.ticks = ticks; }
        WorldTime next() { return values()[(ordinal() + 1) % values().length]; }
        static WorldTime parse(String value) {
            try { return valueOf(value.toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException | NullPointerException ignored) { return SERVER; }
        }
        void apply(Player player) {
            if (this == SERVER) player.resetPlayerTime();
            else player.setPlayerTime(ticks, false);
        }
    }

    public record Preferences(boolean chat, boolean tpa, boolean tpahere, boolean rekit, WorldTime time) {}
    private static final Preferences DEFAULT = new Preferences(true, true, true, true, WorldTime.SERVER);
    private static final class SettingsHolder implements InventoryHolder {
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "players.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        for (String key : data.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                preferences.put(uuid, new Preferences(data.getBoolean(key + ".chat", true),
                        data.getBoolean(key + ".tpa", true), data.getBoolean(key + ".tpahere", true),
                        data.getBoolean(key + ".rekit", true), WorldTime.parse(data.getString(key + ".world-time", "SERVER"))));
                if (data.getBoolean(key + ".night-vision", false)) nightVision.add(uuid);
            } catch (IllegalArgumentException ignored) {}
        }
        getCommand("settings").setExecutor(this);
        getCommand("nightvision").setExecutor(this);
        getCommand("nightvision").setTabCompleter(this);
        Bukkit.getPluginManager().registerEvents(this, core());
        Bukkit.getOnlinePlayers().forEach(this::applySettings);
        Bukkit.getScheduler().runTaskTimer(core(), () -> Bukkit.getOnlinePlayers().forEach(p -> {
            if (nightVision.contains(p.getUniqueId())) applyNightVision(p);
        }), 40L, 40L);
    }

    @Override public void onDisable() {
        saveData();
        Bukkit.getOnlinePlayers().forEach(this::removeOwnNightVision);
    }

    private Preferences get(UUID id) { return preferences.getOrDefault(id, DEFAULT); }
    public boolean allowsChat(UUID id) { return get(id).chat(); }
    public boolean allowsTpa(UUID id) { return get(id).tpa(); }
    public boolean allowsTpaHere(UUID id) { return get(id).tpahere(); }
    public boolean rekitOnRespawn(UUID id) { return get(id).rekit(); }
    private void applyTime(Player player) { get(player.getUniqueId()).time().apply(player); }

    private void applySettings(Player player) { applyTime(player); applyNightVision(player); }
    private boolean ownEffect(PotionEffect effect) {
        return effect != null && effect.getDuration() == PotionEffect.INFINITE_DURATION && effect.getAmplifier() == 0
                && !effect.isAmbient() && !effect.hasParticles() && !effect.hasIcon();
    }
    private void removeOwnNightVision(Player player) {
        if (ownEffect(player.getPotionEffect(PotionEffectType.NIGHT_VISION))) player.removePotionEffect(PotionEffectType.NIGHT_VISION);
    }
    private void applyNightVision(Player player) {
        if (!nightVision.contains(player.getUniqueId())) return;
        if (player.getPotionEffect(PotionEffectType.NIGHT_VISION) == null)
            player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, PotionEffect.INFINITE_DURATION, 0, false, false, false));
    }
    private void setNightVision(Player player, boolean enabled) {
        UUID id = player.getUniqueId();
        preferences.putIfAbsent(id, DEFAULT);
        if (enabled) { nightVision.add(id); applyNightVision(player); }
        else { nightVision.remove(id); removeOwnNightVision(player); }
        saveData();
        player.sendMessage(de.minenight.allinone.MineNightMessages.format("Night Vision " + (enabled ? "§aenabled." : "§cdisabled.")));
    }
    // Prevent the totem's vanilla effect-clear from ever removing our Night Vision.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTotemEffectClear(org.bukkit.event.entity.EntityPotionEffectEvent event) {
        if (event.getCause() != org.bukkit.event.entity.EntityPotionEffectEvent.Cause.TOTEM
                || event.getModifiedType() != PotionEffectType.NIGHT_VISION
                || !(event.getEntity() instanceof Player player)
                || !nightVision.contains(player.getUniqueId())) return;
        if (event.getAction() == org.bukkit.event.entity.EntityPotionEffectEvent.Action.CLEARED
                || event.getAction() == org.bukkit.event.entity.EntityPotionEffectEvent.Action.REMOVED)
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotemResurrect(org.bukkit.event.entity.EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player) || !nightVision.contains(player.getUniqueId())) return;
        Bukkit.getScheduler().runTask(core(), () -> { if (player.isOnline()) applyNightVision(player); });
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) { applySettings(event.getPlayer()); }
    @EventHandler public void onWorldChange(PlayerChangedWorldEvent event) { applySettings(event.getPlayer()); }
    @EventHandler public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(core(), () -> { if (player.isOnline()) applySettings(player); });
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(de.minenight.allinone.MineNightMessages.format("This command is for players only."));
            return true;
        }
        if (command.getName().equalsIgnoreCase("nightvision")) {
            if (args.length == 0) setNightVision(player, !nightVision.contains(player.getUniqueId()));
            else if (args.length == 1 && (args[0].equalsIgnoreCase("on") || args[0].equalsIgnoreCase("off"))) setNightVision(player, args[0].equalsIgnoreCase("on"));
            else player.sendMessage(de.minenight.allinone.MineNightMessages.format("Usage: /nightvision [on|off]"));
            return true;
        }
        if (args.length != 0) {
            player.sendMessage(de.minenight.allinone.MineNightMessages.format(mini.deserialize("<#B7C7E8>Usage: <white>/settings")));
            return true;
        }
        SettingsHolder holder = new SettingsHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, mini.deserialize(getConfig().getString("gui.title", "<gradient:#4B63C4:#91B2FF>MineNight Settings</gradient>")));
        holder.inventory = inv;
        refresh(inv, player.getUniqueId());
        player.openInventory(inv);
        return true;
    }

    private void refresh(Inventory inv, UUID id) {
        Preferences p = get(id);
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fillerMeta = filler.getItemMeta();
        fillerMeta.displayName(Component.empty());
        filler.setItemMeta(fillerMeta);
        for (int slot = 0; slot < inv.getSize(); slot++) inv.setItem(slot, filler);
        inv.setItem(10, setting(Material.PAPER, "Chat Messages", p.chat(), "Show or hide player chat", "messages"));
        inv.setItem(11, setting(Material.ENDER_PEARL, "TPA Requests", p.tpa(), "Allow /tpa requests", "from other players"));
        inv.setItem(12, setting(Material.CHORUS_FRUIT, "TPAHere Requests", p.tpahere(), "Allow /tpahere requests", "from other players"));
        if (core().module("tpa") instanceof de.minenight.tpa.MineNightTPA tpa)
            inv.setItem(13, setting(Material.COMPASS, "Auto Accept TPA", tpa.isAutoAccept(id), "Automatically accept incoming", "teleport requests"));
        if (core().module("tab") instanceof de.minenight.tab.MineNightTab tab)
            inv.setItem(14, setting(Material.NAME_TAG, "Server Address", tab.isIpVisible(id), "Show the server address", "above your hotbar"));
        inv.setItem(15, setting(Material.SHULKER_BOX, "Rekit on Respawn", p.rekit(), "Automatically load your", "last used kit on respawn"));
        ItemStack clock = new ItemStack(Material.CLOCK);
        ItemMeta meta = clock.getItemMeta();
        MenuTooltip.setting(meta, "World Time", List.of("Set your personal", "ingame world time"), "Selected", p.time().name(), true, "Click to cycle");
        clock.setItemMeta(meta);
        inv.setItem(16, clock);
        inv.setItem(22, setting(Material.GOLDEN_CARROT, "Night Vision", nightVision.contains(id), "See clearly in the dark", "without particles"));
    }

    private ItemStack setting(Material material, String name, boolean enabled, String... description) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        MenuTooltip.setting(meta, name, List.of(description), "Status", enabled ? "ON" : "OFF", enabled, "Click to toggle");
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof SettingsHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        UUID id = player.getUniqueId();
        int slot = event.getSlot();
        if (slot == 22) {
            setNightVision(player, !nightVision.contains(id));
        } else if (slot == 13 && core().module("tpa") instanceof de.minenight.tpa.MineNightTPA tpa) {
            tpa.toggleAuto(player);
        } else if (slot == 14 && core().module("tab") instanceof de.minenight.tab.MineNightTab tab) {
            tab.setIpVisible(player, !tab.isIpVisible(id));
        } else {
            Preferences old = get(id);
            Preferences next = switch (slot) {
                case 10 -> new Preferences(!old.chat(), old.tpa(), old.tpahere(), old.rekit(), old.time());
                case 11 -> new Preferences(old.chat(), !old.tpa(), old.tpahere(), old.rekit(), old.time());
                case 12 -> new Preferences(old.chat(), old.tpa(), !old.tpahere(), old.rekit(), old.time());
                case 15 -> new Preferences(old.chat(), old.tpa(), old.tpahere(), !old.rekit(), old.time());
                case 16 -> new Preferences(old.chat(), old.tpa(), old.tpahere(), old.rekit(), old.time().next());
                default -> null;
            };
            if (next == null) return;
            preferences.put(id, next);
            saveData();
            if (slot == 11 && !next.tpa()) discardRequests(id, false);
            if (slot == 12 && !next.tpahere()) discardRequests(id, true);
            if (slot == 16) applyTime(player);
        }
        refresh(event.getView().getTopInventory(), id);
        player.playSound(player.getLocation(), org.bukkit.Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
    }

    private void discardRequests(UUID id, boolean here) {
        if (core().module("tpa") instanceof de.minenight.tpa.MineNightTPA tpa) tpa.cancelIncoming(id, here);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof SettingsHolder) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        event.viewers().removeIf(viewer -> viewer instanceof Player player && !allowsChat(player.getUniqueId()));
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("nightvision") && args.length == 1)
            return List.of("on", "off").stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }

    private void saveData() {
        if (data == null) return;
        for (Map.Entry<UUID, Preferences> entry : preferences.entrySet()) {
            String key = entry.getKey().toString();
            Preferences p = entry.getValue();
            data.set(key + ".chat", p.chat());
            data.set(key + ".tpa", p.tpa());
            data.set(key + ".tpahere", p.tpahere());
            data.set(key + ".rekit", p.rekit());
            data.set(key + ".world-time", p.time().name());
            data.set(key + ".night-vision", nightVision.contains(entry.getKey()));
        }
        try { data.save(dataFile); }
        catch (IOException exception) { getLogger().warning("Unable to save player settings: " + exception.getMessage()); }
    }
}
