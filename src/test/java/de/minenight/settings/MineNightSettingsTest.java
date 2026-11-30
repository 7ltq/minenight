package de.minenight.settings;

import de.minenight.settings.MineNightSettings.WorldTime;

public final class MineNightSettingsTest {
    public static void main(String[] args) {
        WorldTime time = WorldTime.SERVER;
        for (WorldTime expected : new WorldTime[]{WorldTime.DAY, WorldTime.SUNSET, WorldTime.NIGHT, WorldTime.SUNRISE, WorldTime.SERVER}) {
            time = time.next();
            if (time != expected) throw new AssertionError("Unexpected time: " + time);
        }
        if (WorldTime.parse("night") != WorldTime.NIGHT || WorldTime.parse("invalid") != WorldTime.SERVER
                || WorldTime.parse(null) != WorldTime.SERVER) throw new AssertionError("Invalid time parsing");
        if (WorldTime.DAY.ticks != 6000 || WorldTime.NIGHT.ticks != 18000) throw new AssertionError("Unexpected time value");
    }
}
