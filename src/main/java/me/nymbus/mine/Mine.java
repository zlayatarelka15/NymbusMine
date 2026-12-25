package me.nymbus.mine;

import org.bukkit.Location;
import org.bukkit.entity.TextDisplay;

/** Одна автошахта: область, текущая редкость, таймер и голограмма. */
public final class Mine {
    final String name;
    final String world;
    final int minX, minY, minZ, maxX, maxY, maxZ;
    String rarity;
    int secondsLeft;
    boolean filling;
    Location hologram;      // null, если голограммы нет
    TextDisplay display;

    Mine(String name, String world, int x1, int y1, int z1, int x2, int y2, int z2) {
        this.name = name;
        this.world = world;
        this.minX = Math.min(x1, x2);
        this.minY = Math.min(y1, y2);
        this.minZ = Math.min(z1, z2);
        this.maxX = Math.max(x1, x2);
        this.maxY = Math.max(y1, y2);
        this.maxZ = Math.max(z1, z2);
    }

    long volume() {
        return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
    }

    boolean contains(Location l) {
        return l.getWorld().getName().equals(world)
                && l.getBlockX() >= minX && l.getBlockX() <= maxX
                && l.getBlockY() >= minY && l.getBlockY() <= maxY
                && l.getBlockZ() >= minZ && l.getBlockZ() <= maxZ;
    }
}
