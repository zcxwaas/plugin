package me.speedrunnerhunter;

import org.bukkit.plugin.java.JavaPlugin;

public final class Main extends JavaPlugin {
    private GameManager gameManager;

    @Override public void onEnable() {
        saveDefaultConfig();
        gameManager = new GameManager(this);
        getServer().getPluginManager().registerEvents(new GameListener(this, gameManager), this);
        getCommand("svh").setExecutor(new GameCommand(this, gameManager));
        getCommand("svh").setTabCompleter(new GameCommand(this, gameManager));
        getLogger().info("SpeedrunnerVsHunter enabled.");
    }

    @Override public void onDisable() {
        if (gameManager != null) gameManager.shutdown();
    }
}
