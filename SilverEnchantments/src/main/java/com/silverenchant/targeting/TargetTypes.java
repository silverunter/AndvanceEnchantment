package com.silverenchant.targeting;

import org.bukkit.entity.EntityType;

import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

/**
 * 实体类型名的规范化与存在性检查。
 *
 * <p>{@link EntityType} 是普通枚举，离线可以正常求值；万一某个环境下静态初始化失败，
 * 这里一律「当作合法」处理——校验宁可漏报，也不能因为查不了一张表就把服务器启动拦下来。</p>
 */
public final class TargetTypes {

    private static final Map<String, Boolean> KNOWN = new ConcurrentHashMap<>();

    private TargetTypes() {
    }

    /** 去命名空间前缀、空格转下划线、转大写。 */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        int colon = value.indexOf(':');
        if (colon >= 0) {
            value = value.substring(colon + 1);
        }
        return value.toUpperCase(Locale.ROOT);
    }

    public static boolean isKnown(String raw) {
        String name = normalize(raw);
        if (name.isEmpty()) {
            return false;
        }
        return KNOWN.computeIfAbsent(name, TargetTypes::lookup);
    }

    private static boolean lookup(String name) {
        try {
            EntityType.valueOf(name);
            return true;
        } catch (IllegalArgumentException missing) {
            return false;
        } catch (Throwable unavailable) {
            // 注册表/依赖不可用时不阻断校验
            return true;
        }
    }
}
