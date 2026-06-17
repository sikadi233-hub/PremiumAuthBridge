package com.example.premiumauthbridge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MojangChecker {

    private final Config config;
    private final HttpClient httpClient;

    // 缓存：用户名 -> (是否正版, UUID, 过期时间)
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    // 速率限制计数器
    private int requestCount = 0;
    private Instant rateLimitReset = Instant.now().plusSeconds(60);

    public MojangChecker(Config config) {
        this.config = config;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    /**
     * 检查 Minecraft 用户名是否为正版账号
     * @return PremiumResult 包含是否正版和 UUID（如果正版）
     */
    public PremiumResult checkPremium(String username) {
        // 1. 检查缓存
        CacheEntry cached = cache.get(username.toLowerCase());
        if (cached != null && Instant.now().isBefore(cached.expiry)) {
            if (config.isDebug()) {
                System.out.println("[PremiumAuthBridge] 缓存命中: " + username + " -> " + cached.premium);
            }
            return new PremiumResult(cached.premium, cached.uuid);
        }

        // 2. 速率限制检查
        if (!checkRateLimit()) {
            if (config.isDebug()) {
                System.out.println("[PremiumAuthBridge] 速率限制，跳过检查: " + username);
            }
            return PremiumResult.RATE_LIMITED;
        }

        // 3. 调用 Mojang API
        try {
            String url = "https://api.mojang.com/users/profiles/minecraft/" + username;
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            requestCount++;

            if (response.statusCode() == 200 && !response.body().isEmpty()) {
                // 正版账号：解析 UUID
                JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                String uuidString = json.get("id").getAsString();
                UUID uuid = formatUUID(uuidString);

                // 缓存结果
                cacheResult(username, true, uuid);

                if (config.isDebug()) {
                    System.out.println("[PremiumAuthBridge] Mojang 正版: " + username + " -> " + uuid);
                }
                return new PremiumResult(true, uuid);

            } else if (response.statusCode() == 204) {
                // 非正版账号
                cacheResult(username, false, null);

                if (config.isDebug()) {
                    System.out.println("[PremiumAuthBridge] 非正版: " + username);
                }
                return new PremiumResult(false, null);

            } else {
                // API 异常，视为离线玩家
                cacheResult(username, false, null);
                return new PremiumResult(false, null);
            }

        } catch (Exception e) {
            // 网络错误，视为离线玩家（保证玩家能正常进入）
            if (config.isDebug()) {
                System.out.println("[PremiumAuthBridge] API 调用失败: " + e.getMessage());
            }
            return new PremiumResult(false, null);
        }
    }

    /**
     * 速率限制检查
     */
    private synchronized boolean checkRateLimit() {
        Instant now = Instant.now();
        if (now.isAfter(rateLimitReset)) {
            // 重置计数器
            requestCount = 0;
            rateLimitReset = now.plusSeconds(60);
        }
        return requestCount < config.getRateLimit();
    }

    /**
     * 缓存检查结果
     */
    private void cacheResult(String username, boolean premium, UUID uuid) {
        Instant expiry = Instant.now().plusSeconds(config.getCacheTtlMinutes() * 60L);
        cache.put(username.toLowerCase(), new CacheEntry(premium, uuid, expiry));
    }

    /**
     * 清除过期缓存
     */
    public void cleanCache() {
        Instant now = Instant.now();
        cache.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expiry));
    }

    public void shutdown() {
        cache.clear();
        httpClient.close();
    }

    /**
     * 将 Mojang UUID 字符串（无连字符）格式化为标准 UUID
     * 例: "23254fad094237a5beb5a95e5e1817c3" -> UUID
     */
    private UUID formatUUID(String uuidWithoutDashes) {
        String formatted = uuidWithoutDashes.replaceFirst(
                "(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})",
                "$1-$2-$3-$4-$5"
        );
        return UUID.fromString(formatted);
    }

    // ========== 内部类 ==========

    public static class PremiumResult {
        public static final PremiumResult RATE_LIMITED = new PremiumResult(false, null);

        public final boolean isPremium;
        public final UUID uuid;

        public PremiumResult(boolean isPremium, UUID uuid) {
            this.isPremium = isPremium;
            this.uuid = uuid;
        }
    }

    private static class CacheEntry {
        final boolean premium;
        final UUID uuid;
        final Instant expiry;

        CacheEntry(boolean premium, UUID uuid, Instant expiry) {
            this.premium = premium;
            this.uuid = uuid;
            this.expiry = expiry;
        }
    }
}