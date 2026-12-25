package me.nymbus.mine;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class MineCommand implements TabExecutor {

    private static final List<String> SUB = List.of("pos1", "pos2", "create", "delete",
            "reset", "holo", "delholo", "list", "reload");

    private final Main plugin;
    private final MineManager manager;
    private final Map<UUID, Location> pos1 = new HashMap<>();
    private final Map<UUID, Location> pos2 = new HashMap<>();

    MineCommand(Main plugin, MineManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    private void say(CommandSender to, String text) {
        to.sendMessage(MineManager.color("&8[&bNymbusMine&8] &7" + text));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        String name = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : null;

        switch (sub) {
            case "pos1", "pos2" -> {
                if (!(sender instanceof Player p)) {
                    say(sender, "&cТолько для игрока.");
                    return true;
                }
                Block target = p.getTargetBlockExact(6);
                Location l = target != null ? target.getLocation() : p.getLocation();
                (sub.equals("pos1") ? pos1 : pos2).put(p.getUniqueId(), l);
                say(p, "Точка " + sub + ": &f" + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ());
            }
            case "create" -> create(sender, name);
            case "delete", "reset", "holo", "delholo" -> {
                Mine mine = name == null ? null : manager.mines.get(name);
                if (mine == null) {
                    say(sender, "&cШахта не найдена. /mine list");
                    return true;
                }
                switch (sub) {
                    case "delete" -> {
                        manager.removeHologram(mine);
                        manager.mines.remove(mine.name);
                        manager.save();
                        say(sender, "Шахта удалена.");
                    }
                    case "reset" -> {
                        MineManager.Rarity forced = null;
                        if (args.length > 2) {
                            forced = manager.rarities.get(args[2].toLowerCase(Locale.ROOT));
                            if (forced == null) {
                                say(sender, "&cРедкости: &f" + String.join(", ", manager.rarities.keySet()));
                                return true;
                            }
                        }
                        say(sender, manager.reset(mine, forced) ? "Шахта обновляется." : "&cСейчас обновить нельзя.");
                    }
                    case "holo" -> {
                        if (!(sender instanceof Player p)) {
                            say(sender, "&cТолько для игрока.");
                            return true;
                        }
                        manager.removeHologram(mine);
                        mine.hologram = p.getLocation().add(0, 2.2, 0);
                        manager.save();
                        manager.updateHologram(mine);
                        say(p, "Голограмма установлена.");
                    }
                    default -> {
                        manager.removeHologram(mine);
                        mine.hologram = null;
                        manager.save();
                        say(sender, "Голограмма удалена.");
                    }
                }
            }
            case "list" -> say(sender, "Шахты: &f" + String.join(", ", manager.mines.keySet()));
            case "reload" -> {
                plugin.reloadConfig();
                manager.loadRarities();
                say(sender, "&aКонфиг перезагружен.");
            }
            default -> say(sender, "/mine " + String.join("|", SUB));
        }
        return true;
    }

    private void create(CommandSender sender, String name) {
        if (!(sender instanceof Player p)) {
            say(sender, "&cТолько для игрока.");
            return;
        }
        Location a = pos1.get(p.getUniqueId());
        Location b = pos2.get(p.getUniqueId());
        if (name == null || !name.matches("[a-z0-9_]+")) {
            say(p, "&cИмя: латиница, цифры, _. Пример: /mine create main");
        } else if (manager.mines.containsKey(name)) {
            say(p, "&cТакая шахта уже есть.");
        } else if (a == null || b == null || !a.getWorld().equals(b.getWorld())) {
            say(p, "&cСначала /mine pos1 и /mine pos2 в одном мире.");
        } else {
            Mine mine = new Mine(name, a.getWorld().getName(), a.getBlockX(), a.getBlockY(), a.getBlockZ(),
                    b.getBlockX(), b.getBlockY(), b.getBlockZ());
            long max = plugin.getConfig().getLong("max-volume", 100000);
            if (mine.volume() > max) {
                say(p, "&cСлишком большая область: " + mine.volume() + " > " + max);
                return;
            }
            manager.mines.put(name, mine);
            manager.reset(mine, null);
            say(p, "&aШахта создана: &f" + mine.volume() + " блоков.");
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) options.addAll(SUB);
        else if (args.length == 2) options.addAll(manager.mines.keySet());
        else if (args.length == 3 && args[0].equalsIgnoreCase("reset")) options.addAll(manager.rarities.keySet());
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(o -> !o.startsWith(prefix));
        return options;
    }
}
