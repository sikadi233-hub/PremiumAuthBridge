package com.example.premiumauthbridge;

import org.bukkit.configuration.file.FileConfiguration;

public class Config {

    private final PremiumAuthBridge plugin;
    private FileConfiguration config;

    public Config(PremiumAuthBridge plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        this.config = plugin.getConfig();
    }

    public boolean isAutoRegister() {
        return config.getBoolean("auto-register", true);
    }

    public boolean isAutoLogin() {
        return config.getBoolean("auto-login", true);
    }

    public boolean isPremiumUuid() {
        return config.getBoolean("premium-uuid", true);
    }

    public boolean isForwardSkin() {
        return config.getBoolean("forward-skin", true);
    }

    public int getCacheTtlMinutes() {
        return config.getInt("cache-ttl", 30);
    }

    public int getRateLimit() {
        return config.getInt("rate-limit", 60);
    }

    public boolean isDebug() {
        return config.getBoolean("debug", false);
    }

    public FileConfiguration getConfig() {
        return config;
    }
}