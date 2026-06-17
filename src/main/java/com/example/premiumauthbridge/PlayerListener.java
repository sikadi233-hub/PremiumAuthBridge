package com.example.premiumauthbridge;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerListener implements Listener {

    private final PremiumAuthBridge plugin;
    private final AuthMeService authMeService;
    private final MojangChecker mojangChecker;
    private final Config config;

    // 存储异步检查结果，key = 玩家名（小写）
    private final Map<String, PremiumInfo> premiumCache = new ConcurrentHashMap<>();

    public PlayerListener(PremiumAuthBridge plugin, AuthMeService authMeService,
                          MojangChecker mojangChecker, Config config) {
        this.plugin = plugin;
        this.authMeService = authMeService;
        this.mojangChecker = mojangChecker;
        this.config = config;
    }

    /**
     * 在玩家异步预登录时检查 Mojang 正版状态
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onAsyncPreLogin(AsyncPlayerPreLoginEvent event) {
        String playerName = event.getName();
        MojangChecker.PremiumResult result = mojangChecker.checkPremium(playerName);

        if (result == MojangChecker.PremiumResult.RATE_LIMITED) {
            // 速率限制，不做判断，交给 AuthMe
            plugin.getLogger().warning("Mojang API 速率限制，跳过 " + playerName + " 的正版检查");
            return;
        }

        UUID mojangUuid = null;
        if (result.isPremium && result.uuid != null) {
            mojangUuid = result.uuid;
            if (config.isDebug()) {
                plugin.getLogger().info("[预登录] " + playerName + " 是正版账号，UUID: " + mojangUuid);
            }
        }

        // 存储结果供 PlayerJoinEvent 使用
        premiumCache.put(playerName.toLowerCase(),
                new PremiumInfo(result.isPremium, mojangUuid));
    }

    /**
     * 玩家加入时处理自动注册和自动登录
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        String playerName = player.getName();

        // 获取预登录检查结果
        PremiumInfo info = premiumCache.remove(playerName.toLowerCase());
        if (info == null) {
            // 没有缓存（异常情况），跳过处理
            return;
        }

        if (!info.isPremium) {
            // 不是正版玩家，不干预 AuthMe
            if (config.isDebug()) {
                plugin.getLogger().info("[加入] " + playerName + " 是离线玩家，交给 AuthMe 处理");
            }
            return;
        }

        // === 正版玩家处理 ===
        boolean needRegister = !authMeService.isRegistered(playerName);

        if (needRegister && config.isAutoRegister()) {
            // 自动注册
            String generatedPassword = authMeService.register(playerName);
            if (generatedPassword != null) {
                plugin.getLogger().info("✓ 已为正版玩家 " + playerName + " 自动注册 AuthMe 账户");
            } else {
                plugin.getLogger().warning("✗ 无法为 " + playerName + " 自动注册，可能已经存在");
            }
        }

        if (config.isAutoLogin()) {
            // 延迟 1 tick 执行，确保 AuthMe 已完成初始化
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    boolean success = authMeService.forceLogin(player);
                    if (success) {
                        player.sendMessage("§a✓ 正版验证通过，已自动登录！");
                        plugin.getLogger().info("✓ " + playerName + " 已自动登录（正版）");

                        // 可选：设置正版皮肤（需要额外实现）
                        if (config.isForwardSkin() && info.mojangUuid != null) {
                            setPlayerSkin(player, info.mojangUuid);
                        }
                    } else {
                        plugin.getLogger().warning("✗ 无法强制登录 " + playerName);
                    }
                }
            }, 5L); // 延迟 5 ticks 等待 AuthMe 完全初始化
        }
    }

    /**
     * 设置玩家皮肤（通过 Mojang UUID 获取皮肤数据并应用）
     * 这里提供基础实现，完整皮肤功能可扩展
     */
    private void setPlayerSkin(Player player, UUID mojangUuid) {
        // 皮肤设置需要更复杂的实现（调用 Mojang Session API）
        // 这里留作扩展点，可用 SkinRestorer 等插件代替
        if (config.isDebug()) {
            plugin.getLogger().info("皮肤设置功能待实现，建议配合 SkinRestorer 插件使用");
        }
    }

    // ========== 内部类 ==========

    private static class PremiumInfo {
        final boolean isPremium;
        final UUID mojangUuid;

        PremiumInfo(boolean isPremium, UUID mojangUuid) {
            this.isPremium = isPremium;
            this.mojangUuid = mojangUuid;
        }
    }
}