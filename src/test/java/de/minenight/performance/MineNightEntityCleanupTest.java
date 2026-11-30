package de.minenight.performance;

import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;

public final class MineNightEntityCleanupTest {
    public static void main(String[] args) {
        verify(false, TeleportCause.ENDER_PEARL, false, 100.0);
        verify(false, TeleportCause.ENDER_PEARL, true, 0.0);
        verify(true, TeleportCause.COMMAND, false, 100.0);
        verify(true, TeleportCause.COMMAND, true, 0.0);
        verify(false, TeleportCause.COMMAND, false, 1.0);
        verify(true, TeleportCause.PLUGIN, false, 4.0);
    }

    private static void verify(boolean expected, TeleportCause cause, boolean worldChanged, double distanceSquared) {
        boolean actual = MineNightEntityCleanup.shouldCleanupTeleport(cause, worldChanged, distanceSquared, 4.0);
        if (actual != expected) throw new AssertionError("Unexpected cleanup decision for " + cause);
    }
}
