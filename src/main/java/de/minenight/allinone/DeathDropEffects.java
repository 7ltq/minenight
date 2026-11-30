package de.minenight.allinone;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

public final class DeathDropEffects {
    private static final NamespacedKey DEATH_DROP = new NamespacedKey("minenight", "death_drop");
    private static final NamespacedKey TIER_ROUND = new NamespacedKey("minenight", "tier_death_round");
    private final MineNightAllInOne plugin;
    private final FileConfiguration config;
    private final Set<PendingTotems> pending = new HashSet<>();

    DeathDropEffects(MineNightAllInOne plugin, FileConfiguration config) {
        this.plugin = plugin;
        this.config = config;
    }

    public static boolean isDeathDrop(Item item) {
        return item.getPersistentDataContainer().has(DEATH_DROP, PersistentDataType.BYTE);
    }

    public static String tierRound(Item item) {
        return item.getPersistentDataContainer().get(TIER_ROUND, PersistentDataType.STRING);
    }

    void handle(PlayerDeathEvent event, String tierRound) {
        if (event.getKeepInventory() || event.getDrops().isEmpty()
                || (tierRound == null && !config.getBoolean("death.compact-drops", true))) return;
        Location origin = event.getEntity().getLocation().clone();
        if (origin.getWorld() == null) return;
        int delay = Math.max(0, Math.min(60, config.getInt("death.totem-delay-seconds", 3))) * 20;
        double radius = config.getDouble("death.drop-spread-radius", 1.0);
        radius = Double.isFinite(radius) ? Math.max(0.0, Math.min(3.0, radius)) : 1.0;
        List<ItemStack> immediate = new ArrayList<>();
        List<ItemStack> totems = new ArrayList<>();
        for (ItemStack stack : event.getDrops()) {
            if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) continue;
            if (delay > 0 && stack.getType() == Material.TOTEM_OF_UNDYING) {
                totems.add(stack.clone());
            } else {
                immediate.add(stack.clone());
            }
        }
        event.getDrops().clear();
        for (ItemStack stack : immediate) drop(origin, stack, radius, tierRound);
        if (!totems.isEmpty()) {
            PendingTotems batch = new PendingTotems(origin, totems, delay,
                    config.getBoolean("death.totem-particles", true), tierRound);
            pending.add(batch);
            batch.runTaskTimer(plugin, 0L, 5L);
        }
    }

    private void drop(Location origin, ItemStack stack, double radius, String tierRound) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Location target = origin.clone();
        if (radius > 0) {
            target.add(random.nextDouble(-radius, radius), 0, random.nextDouble(-radius, radius));
        }
        target.getWorld().dropItemNaturally(target, stack, item -> {
            item.getPersistentDataContainer().set(DEATH_DROP, PersistentDataType.BYTE, (byte) 1);
            if (tierRound != null) item.getPersistentDataContainer().set(TIER_ROUND, PersistentDataType.STRING, tierRound);
        });
    }

    void close() {
        for (PendingTotems batch : List.copyOf(pending)) batch.finish();
    }

    private final class PendingTotems extends BukkitRunnable {
        private final Location origin;
        private final List<ItemStack> stacks;
        private final boolean particles;
        private final String tierRound;
        private int remaining;

        PendingTotems(Location origin, List<ItemStack> stacks, int delay, boolean particles, String tierRound) {
            this.origin = origin;
            this.stacks = stacks;
            this.remaining = delay;
            this.particles = particles;
            this.tierRound = tierRound;
        }

        @Override public void run() {
            if (remaining <= 0) {
                finish();
                return;
            }
            World world = origin.getWorld();
            if (particles && world != null && Bukkit.getWorld(world.getUID()) == world
                    && world.isChunkLoaded(origin.getBlockX() >> 4, origin.getBlockZ() >> 4)) {
                world.spawnParticle(Particle.TOTEM_OF_UNDYING, origin, 20, 0.01, 0.2, 0.01, 0.0);
            }
            remaining -= 5;
        }

        void finish() {
            if (!pending.remove(this)) return;
            cancel();
            World world = origin.getWorld();
            if (world == null || Bukkit.getWorld(world.getUID()) != world) {
                plugin.getLogger().warning("Cannot release delayed totems: death world is no longer loaded.");
                return;
            }
            for (ItemStack stack : stacks) drop(origin, stack, 0.0, tierRound);
        }
    }
}
