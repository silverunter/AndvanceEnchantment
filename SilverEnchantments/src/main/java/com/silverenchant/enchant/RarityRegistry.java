package com.silverenchant.enchant;

import com.silverenchant.validation.Issue;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 稀有度表。
 *
 * <p>与附魔定义一样走「先读成候选快照，校验通过再整体替换」的路线，
 * 这样 rarities.yml 里写错权重时，不会出现稀有度已经换掉、
 * 附魔却因为校验失败留在旧版本的半吊子状态。</p>
 */
public final class RarityRegistry {

    /** 一份不可变的稀有度快照。 */
    public record Snapshot(Map<String, Rarity> values, Rarity fallback) {

        public Snapshot {
            values = Map.copyOf(values);
        }

        public Set<String> ids() {
            return values.keySet();
        }

        public Rarity get(String id) {
            if (id == null) {
                return fallback;
            }
            return values.getOrDefault(id.toLowerCase(Locale.ROOT), fallback);
        }

        public Collection<Rarity> all() {
            return values.values();
        }
    }

    private static volatile Snapshot current = defaults();

    private RarityRegistry() {
    }

    public static Snapshot defaults() {
        Rarity common = Rarity.fallback();
        Map<String, Rarity> values = new LinkedHashMap<>();
        values.put("common", common);
        return new Snapshot(values, common);
    }

    /**
     * 读取 rarities.yml 为候选快照，不改变运行中的状态。
     *
     * @param issues 解析问题会追加到这里；返回 null 表示无法读取
     */
    public static Snapshot read(File file, List<Issue> issues) {
        if (file == null || !file.exists()) {
            issues.add(Issue.warning("rarities.yml", null, "文件不存在，使用内置的默认稀有度"));
            return defaults();
        }

        YamlConfiguration config = new YamlConfiguration();
        try {
            config.load(file);
        } catch (InvalidConfigurationException exception) {
            issues.add(Issue.error("rarities.yml", null, "YAML 语法错误: " + exception.getMessage()));
            return null;
        } catch (IOException exception) {
            issues.add(Issue.error("rarities.yml", null, "无法读取文件: " + exception.getMessage()));
            return null;
        }

        ConfigurationSection section = config.getConfigurationSection("rarities");
        if (section == null) {
            section = config;
        }

        Map<String, Rarity> values = new LinkedHashMap<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(id);
            if (entry == null) {
                continue;
            }
            String key = id.toLowerCase(Locale.ROOT);

            Object rawWeight = entry.get("weight");
            double weight = 100;
            if (rawWeight instanceof Number number) {
                weight = number.doubleValue();
                if (weight < 0) {
                    issues.add(Issue.error("rarities.yml", "rarities." + id + ".weight",
                            "weight 不能为负数: " + weight));
                    weight = 0;
                }
            } else if (rawWeight != null) {
                issues.add(Issue.error("rarities.yml", "rarities." + id + ".weight",
                        "weight 必须是数字，当前为 " + rawWeight));
            }

            Object rawOrder = entry.get("order");
            int order = values.size();
            if (rawOrder instanceof Number number) {
                order = number.intValue();
            } else if (rawOrder != null) {
                issues.add(Issue.error("rarities.yml", "rarities." + id + ".order",
                        "order 必须是整数，当前为 " + rawOrder));
            }

            values.put(key, new Rarity(
                    key,
                    entry.getString("display-name", id),
                    entry.getString("color", "<gray>"),
                    Math.max(0, weight),
                    order));
        }

        if (values.isEmpty()) {
            issues.add(Issue.error("rarities.yml", "rarities", "没有任何稀有度定义"));
            return null;
        }

        Rarity fallback = values.getOrDefault("common", values.values().iterator().next());
        return new Snapshot(values, fallback);
    }

    /** 原子替换当前稀有度表。 */
    public static void apply(Snapshot snapshot) {
        if (snapshot != null) {
            current = snapshot;
        }
    }

    public static Snapshot current() {
        return current;
    }

    public static Rarity get(String id) {
        return current.get(id);
    }

    public static Collection<Rarity> all() {
        return current.all();
    }

    public static Set<String> ids() {
        return current.ids();
    }
}
