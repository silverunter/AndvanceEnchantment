package com.silverenchant.enchant;

import com.silverenchant.diagnostics.RandomSource;
import com.silverenchant.util.ItemUtils;
import com.silverenchant.validation.Issue;
import com.silverenchant.validation.ValidationReport;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 附魔定义的管理者。
 *
 * <p>它自己不再解析 YAML，只做三件事：</p>
 * <ol>
 *   <li>{@link #prepare} 让 {@link EnchantLoader} 在旁路算出一份候选快照与问题清单；</li>
 *   <li>{@link #commit} 在校验通过后一次性替换快照引用（volatile 写，读者永远看到自洽数据）；</li>
 *   <li>对外提供查询接口。</li>
 * </ol>
 *
 * <p>校验不通过时旧快照原封不动，这是 v2.0 里「先 clear 再逐个填」那个缺陷的根治方案。</p>
 */
public final class EnchantManager {

    private final Logger logger;
    private final File directory;
    private final Consumer<String> defaultWriter;
    private final EnchantLoader loader;

    private volatile EnchantSnapshot snapshot = EnchantSnapshot.empty();
    private volatile ValidationReport lastReport = ValidationReport.empty();

    public EnchantManager(Logger logger, File directory, Consumer<String> defaultWriter) {
        this.logger = logger;
        this.directory = directory;
        this.defaultWriter = defaultWriter;
        this.loader = new EnchantLoader(throwable -> logger.log(Level.WARNING, "附魔配置解析异常", throwable));
    }

    // ------------------------------------------------------------------
    // 加载 / 校验 / 提交
    // ------------------------------------------------------------------

    /** 首次启动时把 jar 内的默认附魔释放到目录（已存在则跳过）。 */
    public void ensureDefaults(List<String> defaults) {
        if (directory == null) {
            return;
        }
        if (!directory.exists() && !directory.mkdirs()) {
            logger.severe("无法创建 enchants 目录: " + directory.getAbsolutePath());
            return;
        }
        for (String name : defaults) {
            File target = new File(directory, name);
            if (!target.exists()) {
                defaultWriter.accept(name);
            }
        }
    }

    /** 旧版 {@code enchants.yml} 已不再读取，发现时提示一次。 */
    public void warnLegacy(File dataFolder) {
        if (dataFolder == null) {
            return;
        }
        File legacy = new File(dataFolder, "enchants.yml");
        if (legacy.exists()) {
            logger.warning("检测到旧版 enchants.yml，v2 起附魔定义只从 enchants/ 目录读取，旧文件不会被加载。");
        }
    }

    /**
     * 只读地构建候选快照，不改变任何运行状态。
     */
    public LoadResult prepare(Map<String, Rarity> rarities, Rarity fallback) {
        return loader.read(directory, rarities, fallback);
    }

    /**
     * 提交一份已通过校验的结果。
     *
     * @throws IllegalStateException 结果里还有错误时抛出，避免误提交半成品
     */
    public void commit(LoadResult result) {
        if (result == null || !result.accepted()) {
            throw new IllegalStateException("拒绝提交未通过校验的附魔配置");
        }
        EnchantSnapshot previous = snapshot;
        snapshot = result.snapshot();
        lastReport = result.report();
        logger.info("已加载 " + snapshot.size() + " 个自定义附魔"
                + (result.warningCount() > 0 ? "（" + result.warningCount() + " 处警告）" : "")
                + (previous.size() == snapshot.size() ? "" : "，上次为 " + previous.size() + " 个"));
    }

    /**
     * 一步完成「校验 + 提交」：通过则替换快照，不通过保留旧快照。
     */
    public LoadResult load(Map<String, Rarity> rarities, Rarity fallback) {
        LoadResult result = prepare(rarities, fallback);
        log(result.report());
        if (result.accepted()) {
            commit(result);
        } else {
            logger.severe("附魔配置校验失败：" + result.report().summary()
                    + "，已保留上一份配置（" + snapshot.size() + " 个附魔）");
        }
        return result;
    }

    /** 把问题清单写进控制台。 */
    public void log(ValidationReport report) {
        if (report == null) {
            return;
        }
        for (Issue issue : report.issues()) {
            logger.log(issue.isError() ? Level.SEVERE : Level.WARNING, issue.format());
        }
    }

    public ValidationReport lastReport() {
        return lastReport;
    }

    public EnchantSnapshot snapshot() {
        return snapshot;
    }

    public File directory() {
        return directory;
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    public Optional<EnchantDefinition> find(String id) {
        return Optional.ofNullable(get(id));
    }

    public EnchantDefinition get(String id) {
        return snapshot.get(id);
    }

    /**
     * 把别名/大小写统一成规范 ID。
     */
    public String canonicalId(String id) {
        return snapshot.canonicalId(id);
    }

    public Collection<EnchantDefinition> all() {
        return snapshot.all();
    }

    public List<EnchantDefinition> enabled() {
        List<EnchantDefinition> result = new ArrayList<>();
        for (EnchantDefinition definition : snapshot.all()) {
            if (definition.enabled()) {
                result.add(definition);
            }
        }
        return result;
    }

    public int size() {
        return snapshot.size();
    }

    public boolean applicable(ItemStack item, EnchantDefinition definition) {
        if (ItemUtils.isEmpty(item)) {
            return false;
        }
        if (ItemUtils.isBook(item)) {
            return definition.supportsBook();
        }
        return definition.applicableTo(item.getType());
    }

    /**
     * 返回与目标附魔冲突的已有附魔名称（自定义 + 原版）。
     */
    public List<String> conflictsOn(ItemStack item, EnchantDefinition definition) {
        List<String> conflicts = new ArrayList<>();
        if (ItemUtils.isEmpty(item)) {
            return conflicts;
        }

        for (Map.Entry<String, Integer> entry : EnchantStorage.getEnchants(item).entrySet()) {
            String otherId = entry.getKey();
            if (otherId.equals(definition.id())) {
                continue;
            }
            EnchantDefinition other = get(otherId);
            boolean conflict = definition.conflicts().contains(otherId)
                    || (other != null && other.conflicts().contains(definition.id()));
            if (conflict) {
                conflicts.add(other != null ? other.displayNamePlain() : otherId);
            }
        }

        for (Enchantment enchantment : item.getEnchantments().keySet()) {
            String key = enchantment.getKey().getKey().toLowerCase(java.util.Locale.ROOT);
            if (definition.conflicts().contains(key)) {
                String pretty = key.replace('_', ' ');
                conflicts.add(Character.toUpperCase(pretty.charAt(0)) + pretty.substring(1) + "（原版）");
            }
        }
        return conflicts;
    }

    /**
     * 按权重随机挑选。权重为 0 或负数的条目会被忽略。
     */
    public static EnchantDefinition pickWeighted(List<EnchantDefinition> pool, ToDoubleFunction<EnchantDefinition> weight) {
        double total = 0;
        for (EnchantDefinition definition : pool) {
            total += Math.max(0, weight.applyAsDouble(definition));
        }
        if (pool.isEmpty() || total <= 0) {
            return null;
        }

        double roll = RandomSource.nextDouble() * total;
        double cumulative = 0;
        EnchantDefinition last = null;
        for (EnchantDefinition definition : pool) {
            double value = Math.max(0, weight.applyAsDouble(definition));
            if (value <= 0) {
                continue;
            }
            cumulative += value;
            last = definition;
            if (roll <= cumulative) {
                return definition;
            }
        }
        return last;
    }

    public List<EnchantDefinition> filter(Predicate<EnchantDefinition> predicate) {
        List<EnchantDefinition> result = new ArrayList<>();
        for (EnchantDefinition definition : snapshot.all()) {
            if (definition.enabled() && predicate.test(definition)) {
                result.add(definition);
            }
        }
        return result;
    }
}
