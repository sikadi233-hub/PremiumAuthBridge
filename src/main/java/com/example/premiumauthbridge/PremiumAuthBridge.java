package com.example.premiumauthbridge;

import fr.xephi.authme.api.v3.AuthMeApi;
import org.bukkit.plugin.java.JavaPlugin;

public final class PremiumAuthBridge extends JavaPlugin {

    private static PremiumAuthBridge instance;
    private Config config;
    private AuthMeService authMeService;
    private MojangChecker mojangChecker;
    private PlayerListener playerListener;

    @Override
    public void onEnable() {
        instance = this;

        // 保存默认配置
        saveDefaultConfig();

        // 加载配置
        this.config = new Config(this);

        // 初始化 AuthMe 服务
        try {
            AuthMeApi authMeApi = AuthMeApi.getInstance();
            this.authMeService = new AuthMeService(authMeApi, config);
            getLogger().info("✓ AuthMe API 连接成功");
        } catch (Exception e) {
            getLogger().severe("✗ 无法获取 AuthMe API，插件将禁用！");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // 初始化 Mojang 检查器
        this.mojangChecker = new MojangChecker(config);

        // 注册事件监听
        this.playerListener = new PlayerListener(this, authMeService, mojangChecker, config);
        getServer().getPluginManager().registerEvents(playerListener, this);

        getLogger().info("PremiumAuthBridge v1.0.0 已启用");
        getLogger().info("正版玩家将自动登录，离线玩家需输入密码");
    }

    @Override
    public void onDisable() {
        if (mojangChecker != null) {
            mojangChecker.shutdown();
        }
        getLogger().info("PremiumAuthBridge 已禁用");
    }

    public static PremiumAuthBridge getInstance() {
        return instance;
    }
}