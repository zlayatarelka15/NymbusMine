package me.nymbus.mine;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

public final class MineManager {

    private record Weighted(Material material, double weight) {
    }

    record Rarity(String id, String title, double chance, List<Weighted> blocks) {
        Material randomBlock() {
            double total = 0;
            for (Weighted w : blocks) total += w.weight();
            double roll = ThreadLocalRandom.current().nextDouble(total);
            for (Weighted w : blocks) {
                roll -= w.weight();
                if (roll < 0) return w.material();
            }
            return blocks.get(blocks.size() - 1).material();
        }
    }

    private final Main plugin;
    private final File file;
    final Map<String, Mine> mines = new LinkedHashMap<>();
    final Map<String, Rarity> rarities = new LinkedHashMap<>();

    MineManager(Main plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "mines.yml");
    }

    static Component color(String s) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s);
    }

    int resetSeconds() {
        return Math.max(10, plugin.getConfig().getInt("reset-seconds", 300));
    }

    void loadRarities() {
        rarities.clear();
        ConfigurationSection root = plugin.getConfig().getConfigurationSection("rarities");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection r = root.getConfigurationSection(id);
            if (r == null) continue;
            ConfigurationSection b = r.getConfigurationSection("blocks");
            if (b == null) continue;
            List<Weighted> blocks = new ArrayList<>();
            for (String key : b.getKeys(false)) {
                Material m = Material.matchMaterial(key);
                double weight = b.getDouble(key);
                if (m != null && m.isBlock() && weight > 0) blocks.add(new Weighted(m, weight));
                else plugin.getLogger().warning("Неверный блок или вес: " + key);
            }
            double chance = r.getDouble("chance");
            if (!blocks.isEmpty() && chance >= 0) {
                rarities.put(id, new Rarity(id, r.getString("title", id), chance, blocks));
            }
        }
    }

    private Rarity rollRarity() {
        double total = rarities.values().stream().mapToDouble(Rarity::chance).sum();
        if (total > 0) {
            double roll = ThreadLocalRandom.current().nextDouble(total);
            for (Rarity r : rarities.values()) {
                roll -= r.chance();
                if (roll < 0) return r;
            }
        }
        return rarities.values().iterator().next();
    }

    void loadMines() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        for (String name : data.getKeys(false)) {
            ConfigurationSection s = data.getConfigurationSection(name);
            if (s == null) continue;
            List<Integer> a = s.getIntegerList("area");
            if (a.size() != 6) continue;
            Mine mine = new Mine(name, s.getString("world", "world"),
                    a.get(0), a.get(1), a.get(2), a.get(3), a.get(4), a.get(5));
            mine.rarity = s.getString("rarity");
            mine.secondsLeft = resetSeconds();
            mine.hologram = s.getLocation("hologram");
            mines.put(name, mine);
        }
    }

    void save() {
        YamlConfiguration data = new YamlConfiguration();
        for (Mine m : mines.values()) {
            data.set(m.name + ".world", m.world);
            data.set(m.name + ".area", List.of(m.minX, m.minY, m.minZ, m.maxX, m.maxY, m.maxZ));
            data.set(m.name + ".rarity", m.rarity);
            data.set(m.name + ".hologram", m.hologram);
        }
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Не удалось сохранить mines.yml", e);
        }
    }

    /** Заново заполняет шахту. forced == null означает случайную редкость. */
    boolean reset(Mine mine, Rarity forced) {
        World world = Bukkit.getWorld(mine.world);
        if (world == null || mine.filling || rarities.isEmpty()) return false;

        Rarity rarity = forced != null ? forced : rollRarity();
        mine.rarity = rarity.id();
        mine.secondsLeft = resetSeconds();
        mine.filling = true;
        save();

        if (plugin.getConfig().getStringList("announce").contains(rarity.id())) {
            Bukkit.broadcast(color("&f❄ &7Шахта &f" + mine.name + " &7стала: " + rarity.title() + " &f❄"));
        }

        int perTick = Math.max(100, plugin.getConfig().getInt("blocks-per-tick", 4000));
        new BukkitRunnable() {
            int x = mine.minX, y = mine.minY, z = mine.minZ;

            @Override
            public void run() {
                if (mines.get(mine.name) != mine) {   // шахту удалили
                    cancel();
                    return;
                }
                lift(world, mine);
                for (int i = 0; i < perTick; i++) {
                    world.getBlockAt(x, y, z).setType(rarity.randomBlock(), false);
                    if (++x <= mine.maxX) continue;
                    x = mine.minX;
                    if (++z <= mine.maxZ) continue;
                    z = mine.minZ;
                    if (++y <= mine.maxY) continue;
                    mine.filling = false;
                    cancel();
                    return;
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
        return true;
    }

    /** Поднимает игроков из шахты, чтобы они не застряли в блоках. */
    private void lift(World world, Mine mine) {
        for (Player p : world.getPlayers()) {
            if (mine.contains(p.getLocation())) {
                Location to = p.getLocation();
                to.setY(mine.maxY + 1);
                p.teleport(to);
            }
        }
    }

    /** Раз в секунду: таймеры и голограммы. */
    void tick() {
        for (Mine mine : mines.values()) {
            if (--mine.secondsLeft <= 0) {
                if (!reset(mine, null)) mine.secondsLeft = resetSeconds();
            }
            updateHologram(mine);
        }
    }

    void updateHologram(Mine mine) {
        Location at = mine.hologram;
        if (at == null || at.getWorld() == null) return;
        if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;

        if (mine.display == null || !mine.display.isValid()) {
            mine.display = at.getWorld().spawn(at, TextDisplay.class, d -> {
                d.setPersistent(false);           // не сохраняется в мире, дублей не будет
                d.setBillboard(Display.Billboard.CENTER);
                d.setShadowed(true);
                d.setBackgroundColor(Color.fromARGB(90, 0, 0, 0));
            });
        }
        Rarity r = mine.rarity == null ? null : rarities.get(mine.rarity);
        String time = String.format("%d:%02d", mine.secondsLeft / 60, mine.secondsLeft % 60);
        mine.display.text(color("&f❄ &b&lАВТОШАХТА &f❄\n"
                + (r == null ? "&7Ожидает обновления" : r.title())
                + "\n&7Обновление через &f" + time));
    }

    void removeHologram(Mine mine) {
        if (mine.display != null) mine.display.remove();
        mine.display = null;
    }
}
