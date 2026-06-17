package com.example.premiumauthbridge;

import fr.xephi.authme.api.v3.AuthMeApi;
import org.bukkit.entity.Player;

import java.security.SecureRandom;
import java.util.Base64;

public class AuthMeService {

    private final AuthMeApi api;
    private final Config config;
    private final SecureRandom random = new SecureRandom();

    public AuthMeService(AuthMeApi api, Config config) {
        this.api = api;
        this.config = config;
    }

    /**
     * 检查玩家是否已在 AuthMe 中注册
     */
    public boolean isRegistered(String playerName) {
        return api.isRegistered(playerName);
    }

    /**
     * 为玩家生成随机密码并注册 AuthMe 账户
     * @return 生成的密码，如果失败返回 null
     */
    public String register(String playerName) {
        String password = generateRandomPassword(16);
        try {
            // AuthMe 5.6 API: registerPlayer(name, password)
            if (api.registerPlayer(playerName, password)) {
                return password;
            }
        } catch (Exception e) {
            // 兼容旧版 API
            try {
                // 有些版本用 player 对象
                Player player = org.bukkit.Bukkit.getPlayer(playerName);
                if (player != null) {
                    api.registerPlayer(playerName, password);
                    return password;
                }
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        }
        return null;
    }

    /**
     * 强制登录玩家（跳过密码验证）
     */
    public boolean forceLogin(Player player) {
        try {
            api.forceLogin(player);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 检查玩家当前是否已登录
     */
    public boolean isAuthenticated(Player player) {
        return api.isAuthenticated(player);
    }

    /**
     * 生成指定长度的安全随机密码
     */
    private String generateRandomPassword(int length) {
        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        // 使用 base64 编码并截取，确保可打印字符
        String base64 = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return base64.substring(0, Math.min(length, base64.length()));
    }
}