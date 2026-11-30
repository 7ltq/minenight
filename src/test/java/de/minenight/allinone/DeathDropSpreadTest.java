package de.minenight.allinone;

import org.bukkit.Location;
import org.bukkit.util.Vector;

public final class DeathDropSpreadTest {
    public static void main(String[] args) {
        Vector original = new Vector(0.2, 0.25, -0.3);
        Vector scaled = KitModule.compactDeathVelocity(original);
        near(scaled.getX(), 0.058);
        near(scaled.getY(), 0.25);
        near(scaled.getZ(), -0.087);
        Vector limited = KitModule.limitDeathVelocity(new Vector(0.6, 0.8, -0.8));
        near(limited.getX(), 0.0696);
        near(limited.getY(), 0.8);
        near(limited.getZ(), -0.0928);
        Vector slow = KitModule.limitDeathVelocity(scaled);
        near(slow.getX(), scaled.getX());
        near(slow.getY(), scaled.getY());
        near(slow.getZ(), scaled.getZ());
        near(original.getX(), 0.2);
        near(original.getZ(), -0.3);
        Location origin = new Location(null, 10.25, 65.32, -4.5);
        if (!KitModule.matchesDeathDropPosition(origin, origin.clone().add(0, 0.00001, 0)))
            throw new AssertionError("Vanilla drop origin must match");
        if (KitModule.matchesDeathDropPosition(origin, origin.clone().add(0.1, 0, 0)))
            throw new AssertionError("Unrelated nearby item must not match");
        if (KitModule.matchesDeathDropPosition(origin, origin.clone().add(0, 1, 0)))
            throw new AssertionError("Different drop height must not match");
    }

    private static void near(double actual, double expected) {
        if (Math.abs(actual - expected) > 1e-9) throw new AssertionError(actual + " != " + expected);
    }
}
