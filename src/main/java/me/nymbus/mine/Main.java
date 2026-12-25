package me.nymbus.mine;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class Main extends JavaPlugin {

    private MineManager manager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        manager = new MineManager(this);
        manager.loadRarities();
        manager.loadMines();

        PluginCommand command = getCommand("mine");
        if (command != null) {
            MineCommand executor = new MineCommand(this, manager);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        getServer().getScheduler().runTaskTimer(this, manager::tick, 20L, 20L);
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.mines.values().forEach(manager::removeHologram);
        }
    }
}
