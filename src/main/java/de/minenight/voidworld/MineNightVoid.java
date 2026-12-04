package de.minenight.voidworld;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.generator.ChunkGenerator;
import java.util.List;
import java.util.Random;

public final class MineNightVoid extends de.minenight.allinone.MineNightModule {
    private final ChunkGenerator generator = new EmptyGenerator();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        String worldName = getConfig().getString("destination.world", "minenight_void");
        World world = Bukkit.getWorld(worldName);
        if (world == null) world = Bukkit.createWorld(new WorldCreator(worldName).generator(generator).generateStructures(false));
        if (world == null) getLogger().severe("Unable to load Void world: " + worldName);
        getLogger().info("Void destination world: " + worldName);
    }

    @Override
    public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        return generator;
    }

    private static final class EmptyGenerator extends ChunkGenerator {
        @Override public boolean shouldGenerateNoise() { return false; }
        @Override public boolean shouldGenerateSurface() { return false; }
        @Override public boolean shouldGenerateCaves() { return false; }
        @Override public boolean shouldGenerateDecorations() { return false; }
        @Override public boolean shouldGenerateMobs() { return false; }
        @Override public boolean shouldGenerateStructures() { return false; }
        @Override public Location getFixedSpawnLocation(World world, Random random) { return new Location(world, 0.5, 65, 0.5); }
    }
}
