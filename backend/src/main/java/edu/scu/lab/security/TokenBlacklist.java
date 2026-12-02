package edu.scu.lab.security;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 令牌黑名单（单机内存实现）。
 *
 * 无状态 JWT 本身无法"提前失效"，而 FR-03 要求退出后旧令牌立即不可用，
 * 故退出时把令牌指纹与过期时间登记于此，过滤器逐次校验。
 * 过期条目会在访问时惰性清理，避免无界增长。
 * 生产环境应替换为 Redis 等共享存储，以支持多实例部署。
 */
@Component
public class TokenBlacklist {

    /** key = token 的 hashCode 字符串，避免把完整令牌留在内存里 */
    private final Map<String, Long> revoked = new ConcurrentHashMap<>();

    public void revoke(String token, long expireAtMillis) {
        revoked.put(fingerprint(token), expireAtMillis);
    }

    public boolean isRevoked(String token) {
        String key = fingerprint(token);
        Long expireAt = revoked.get(key);
        if (expireAt == null) {
            return false;
        }
        if (expireAt < System.currentTimeMillis()) {
            revoked.remove(key);
            return false;
        }
        return true;
    }

    private String fingerprint(String token) {
        return Integer.toHexString(token.hashCode()) + ":" + token.length();
    }
}
