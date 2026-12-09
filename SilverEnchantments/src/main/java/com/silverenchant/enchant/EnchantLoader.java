package com.silverenchant.enchant;

import com.silverenchant.effect.EffectRegistry;
import com.silverenchant.effect.Trigger;
import com.silverenchant.state.Scope;
import com.silverenchant.targeting.Faction;
import com.silverenchant.targeting.TargetKind;
import com.silverenchant.targeting.TargetOrder;
import com.silverenchant.targeting.TargetSpec;
import com.silverenchant.targeting.TargetTypes;
import com.silverenchant.validation.ArgSchemas;
import com.silverenchant.validation.ExpressionProbe;
import com.silverenchant.validation.Issue;
import com.silverenchant.validation.ValidationReport;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.Tag;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * 附魔配置的解析与校验。
 *
 * <p>纯函数式：只读磁盘、只产出「候选快照 + 问题清单」，绝不改动运行中的数据。
 * 因此一次加载要么完整成功，要么留下原封不动的旧快照。</p>
 */
public final class EnchantLoader {

    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_-]{1,48}");
    private static final Pattern VARIABLE_PATTERN = Pattern.compile("[a-z0-9_]{1,48}");
    private static final Set<String> EFFECT_META_KEYS =
            Set.of("id", "triggers", "conditions", "cooldown", "cooldown-scope", "delay-ticks");
    private static final Set<String> CONDITION_META_KEYS = Set.of("id", "invert");

    /** 1.21.4 原版附魔键名，用于判定 conflicts 里的原版条目是否拼写正确。 */
    private static final Set<String> VANILLA_ENCHANTS = Set.of(
            "protection", "fire_protection", "feather_falling", "blast_protection",
            "projectile_protection", "respiration", "aqua_affinity", "thorns",
            "depth_strider", "frost_walker", "binding_curse", "vanishing_curse",
            "sharpness", "smite", "bane_of_arthropods", "knockback", "fire_aspect",
            "looting", "sweeping_edge", "efficiency", "silk_touch", "unbreaking",
            "fortune", "power", "punch", "flame", "infinity", "luck_of_the_sea",
            "lure", "loyalty", "impaling", "riptide", "channeling", "multishot",
            "quick_charge", "piercing", "mending", "density", "breach", "wind_burst");

    private record ParsedFile(EnchantDefinition definition, List<String> aliases) {
    }

    private final java.util.function.Consumer<Throwable> unexpected;

    public EnchantLoader() {
        this(throwable -> {
        });
    }

    public EnchantLoader(java.util.function.Consumer<Throwable> unexpected) {
        this.unexpected = unexpected;
    }

    // ------------------------------------------------------------------
    // 入口
    // ------------------------------------------------------------------

    /**
     * 读取整个 enchants 目录。
     *
     * @param directory 附魔配置目录
     * @param rarities  本次加载使用的稀有度表（可以是尚未提交的候选表）
     * @param fallback  稀有度找不到时的兜底值
     */
    public LoadResult read(File directory, Map<String, Rarity> rarities, Rarity fallback) {
        List<Issue> issues = new ArrayList<>();
        if (directory == null) {
            issues.add(Issue.error("enchants", null, "无法定位 enchants 目录"));
            return new LoadResult(EnchantSnapshot.empty(), new ValidationReport(issues));
        }
        if (!directory.exists() && !directory.mkdirs()) {
            issues.add(Issue.error("enchants", null, "无法创建 enchants 目录: " + directory.getAbsolutePath()));
            return new LoadResult(EnchantSnapshot.empty(), new ValidationReport(issues));
        }

        File html = htmlFile(directory);
        if (html != null && HtmlConfig.exists(html.toPath())) {
            try {
                Map<String, String> entries = HtmlConfig.read(html.toPath(), "silver-enchantments");
                if (entries != null) {
                    List<File> sources = entries.keySet().stream().sorted().map(name -> new File(directory, name)).toList();
                    return readFiles(directory, sources, null, null, null, rarities, fallback, issues, entries);
                }
            } catch (IOException exception) {
                issues.add(Issue.error("enchantments.html", null, exception.getMessage()));
                return new LoadResult(EnchantSnapshot.empty(), new ValidationReport(issues));
            }
        }
        List<File> files = new ArrayList<>();
        collectFiles(directory, files);
        files.sort(Comparator.comparing(file -> relative(directory, file), String.CASE_INSENSITIVE_ORDER));

        return readFiles(directory, files, null, null, null, rarities, fallback, issues);
    }

    static File htmlFile(File directory) {
        return directory == null || directory.getParentFile() == null ? null
                : new File(directory.getParentFile(), "enchantments.html");
    }

    static boolean htmlConfigured(File directory) {
        File html = htmlFile(directory);
        return html != null && HtmlConfig.active(html.toPath());
    }

    static boolean isTransferName(String name) {
        return name != null && name.matches("[a-z0-9_-]{1,48}\\.yml");
    }

    static final long MAX_TRANSFER_BYTES = 128 * 1024L;

    /** Preview an additive import against on-disk definitions, with no writes or live commit. */
    LoadResult previewImport(File directory, File inbox, String name, Map<String, Rarity> rarities, Rarity fallback) {
        List<Issue> issues = new ArrayList<>();
        if (htmlConfigured(directory)) {
            issues.add(Issue.error("enchantments.html", null, "Import definitions in the active HTML configuration editor"));
            return new LoadResult(EnchantSnapshot.empty(), new ValidationReport(issues));
        }
        if (!isTransferName(name)) {
            issues.add(Issue.error("imports", null, "Use a simple lowercase filename such as example.yml"));
            return new LoadResult(EnchantSnapshot.empty(), new ValidationReport(issues));
        }
        var noFollow = java.nio.file.LinkOption.NOFOLLOW_LINKS;
        if (!Files.isDirectory(inbox.toPath(), noFollow) || !Files.isDirectory(directory.toPath(), noFollow)) {
            issues.add(Issue.error("imports", null, "Both imports/ and enchants/ must already exist as directories"));
            return new LoadResult(EnchantSnapshot.empty(), new ValidationReport(issues));
        }
        File candidate = new File(inbox, name);
        try {
            if (!Files.isRegularFile(candidate.toPath(), noFollow)
                    || !candidate.toPath().toRealPath().getParent().equals(inbox.toPath().toRealPath())
                    || Files.size(candidate.toPath()) > MAX_TRANSFER_BYTES) {
                issues.add(Issue.error("imports/" + name, null, "Expected a regular YAML file no larger than 128 KiB"));
                return new LoadResult(EnchantSnapshot.empty(), new ValidationReport(issues));
            }
            List<File> files = new ArrayList<>();
            try (var paths = Files.walk(directory.toPath())) {
                for (var path : paths.toList()) {
                    if (Files.isSymbolicLink(path)) {
                        issues.add(Issue.error("enchants", null, "Preview does not support linked enchant files or directories"));
                    } else if (Files.isRegularFile(path, noFollow)
                            && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".yml")) {
                        files.add(path.toFile());
                    }
                }
            }
            files.sort(Comparator.comparing(file -> relative(directory, file), String.CASE_INSENSITIVE_ORDER));
            if (files.stream().anyMatch(file -> relative(directory, file).equalsIgnoreCase(name))) {
                issues.add(Issue.error("imports/" + name, null, "A root enchant file with this name already exists"));
                return new LoadResult(EnchantSnapshot.empty(), new ValidationReport(issues));
            }
            files.add(candidate);
            return readFiles(directory, files, candidate, null, null, rarities, fallback, issues);
        } catch (IOException | java.io.UncheckedIOException exception) {
            issues.add(Issue.error("imports/" + name, null, "Could not read the preview inputs"));
            return new LoadResult(EnchantSnapshot.empty(), new ValidationReport(issues));
        }
    }

    /** Validate the original bytes in their current on-disk configuration context. */
    ValidationReport validateExport(File directory, File source, String input, Map<String, Rarity> rarities, Rarity fallback) {
        List<Issue> issues = new ArrayList<>();
        List<File> files = new ArrayList<>();
        try (var paths = Files.walk(directory.toPath())) {
            for (var path : paths.toList()) {
                if (Files.isSymbolicLink(path)) {
                    issues.add(Issue.error("enchants", null, "Export does not support linked enchant files or directories"));
                } else if (Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                        && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".yml")) {
                    if (!path.toRealPath().startsWith(directory.toPath().toRealPath())) {
                        issues.add(Issue.error("enchants", null, "An enchant file resolves outside enchants/"));
                    } else {
                        files.add(path.toFile());
                    }
                }
            }
        } catch (IOException | java.io.UncheckedIOException exception) {
            issues.add(Issue.error("enchants", null, "Could not read the export validation inputs"));
        }
        if (!files.contains(source)) {
            issues.add(Issue.error("enchants/" + source.getName(), null, "Export source is not an active root enchant file"));
        }
        if (!issues.isEmpty()) return new ValidationReport(issues);
        files.sort(Comparator.comparing(file -> relative(directory, file), String.CASE_INSENSITIVE_ORDER));
        return readFiles(directory, files, null, source, input, rarities, fallback, issues).report();
    }

    private LoadResult readFiles(File directory, List<File> files, File candidate, File capturedSource,
                                 String capturedInput, Map<String, Rarity> rarities, Rarity fallback, List<Issue> issues) {
        return readFiles(directory, files, candidate, capturedSource, capturedInput, rarities, fallback, issues, Map.of());
    }

    private LoadResult readFiles(File directory, List<File> files, File candidate, File capturedSource,
                                 String capturedInput, Map<String, Rarity> rarities, Rarity fallback, List<Issue> issues,
                                 Map<String, String> htmlSources) {
        Map<String, EnchantDefinition> byId = new LinkedHashMap<>();
        Map<String, String> aliases = new LinkedHashMap<>();
        Map<String, String> idToFile = new LinkedHashMap<>();
        if (files.isEmpty()) {
            issues.add(Issue.warning("enchants", null, "目录中没有找到任何 .yml 配置"));
        }

        for (File file : files) {
            String rel = !htmlSources.isEmpty() ? "enchantments.html/" + file.getName() : file.equals(candidate) ? "imports/" + file.getName() : relative(directory, file);
            ParsedFile parsed;
            try {
                parsed = parseFile(file, rel, rarities, fallback, issues, file.equals(capturedSource) ? capturedInput : htmlSources.get(file.getName()));
            } catch (RuntimeException exception) {
                unexpected.accept(exception);
                issues.add(Issue.error(rel, null, "解析过程中抛出异常: " + describe(exception)));
                continue;
            }
            if (parsed == null) {
                continue;
            }

            EnchantDefinition definition = parsed.definition();
            String existing = idToFile.get(definition.id());
            if (existing != null) {
                issues.add(Issue.error(rel, "id", "附魔 ID '" + definition.id()
                        + "' 与 " + existing + " 重复，本文件已忽略"));
                continue;
            }
            idToFile.put(definition.id(), rel);
            byId.put(definition.id(), definition);

            for (String alias : parsed.aliases()) {
                String owner = aliases.get(alias);
                if (owner != null && !owner.equals(definition.id())) {
                    issues.add(Issue.error(rel, "aliases", "别名 '" + alias + "' 已被 "
                            + owner + " 占用"));
                    continue;
                }
                aliases.put(alias, definition.id());
            }
        }

        validateAliasCollisions(byId, aliases, idToFile, issues);
        validateConflicts(byId, aliases, issues);
        validateResonanceReferences(byId, aliases, idToFile, issues);

        return new LoadResult(new EnchantSnapshot(byId, aliases), new ValidationReport(issues));
    }

    // ------------------------------------------------------------------
    // 单文件
    // ------------------------------------------------------------------

    private ParsedFile parseFile(File file, String rel, Map<String, Rarity> rarities, Rarity fallback,
                                 List<Issue> issues, String capturedInput) {
        YamlConfiguration yaml = readYaml(file, rel, issues, capturedInput);
        if (yaml == null) {
            return null;
        }
        if (yaml.getKeys(false).isEmpty()) {
            issues.add(Issue.error(rel, null, "文件为空或不是有效的 YAML 映射"));
            return null;
        }

        String stem = stripExtension(file.getName());
        String rawId = yaml.getString("id", stem);
        String id = rawId == null ? "" : rawId.trim().toLowerCase(Locale.ROOT);
        if (id.isEmpty()) {
            issues.add(Issue.error(rel, "id", "id 不能为空"));
        } else if (!ID_PATTERN.matcher(id).matches()) {
            issues.add(Issue.error(rel, "id", "id 只能包含小写字母、数字、下划线与短横线，且不超过 48 字符: " + rawId));
        }
        if (!id.equals(stem.toLowerCase(Locale.ROOT))) {
            issues.add(Issue.warning(rel, "id", "id 与文件名不同（" + stem + " → " + id + "），"
                    + "建议保持同名，便于排查"));
        }
        if (id.isEmpty()) {
            return null;
        }

        int maxLevel = readMaxLevel(yaml, rel, issues);

        String displayName = yaml.getString("display-name", stem);
        if (displayName == null || displayName.isBlank()) {
            issues.add(Issue.warning(rel, "display-name", "display-name 为空，将使用文件名展示"));
            displayName = stem;
        }

        Rarity rarity = readRarity(yaml, rarities, fallback, rel, issues);
        EnchantDefinition.Type type = readType(yaml, rel, issues);
        Set<org.bukkit.Material> targets = readTargets(yaml, rel, issues);
        Map<String, String> placeholders = readPlaceholders(yaml, rel, issues);
        List<EffectConfig> effects = readEffects(yaml, rel, issues);
        List<ConditionConfig> conditions = readConditions(yaml.get("conditions"), "conditions", rel, issues);
        if (effects.stream().anyMatch(effect -> !effect.externalTriggers().isEmpty() || effect.triggers().stream().anyMatch(Trigger::hasNoNativeEvent))
                && conditions.stream().anyMatch(c -> c.containsAny(EVENT_CONDITIONS))) {
            issues.add(Issue.error(rel, "conditions", "External and eventless triggers do not have a native Minecraft event"));
        }
        EnchantDefinition.Acquisition acquisition = readAcquisition(
                yaml.getConfigurationSection("acquisition"), rarity, maxLevel, rel, issues);

        EnchantDefinition definition;
        try {
            definition = EnchantDefinition.builder(id)
                    .displayName(displayName)
                    .description(yaml.getStringList("description"))
                    .maxLevel(maxLevel)
                    .enabled(readBoolean(yaml, "enabled", true, rel, issues))
                    .rarity(rarity)
                    .type(type)
                    .targets(targets)
                    .conflicts(lower(yaml.getStringList("conflicts")))
                    .placeholders(placeholders)
                    .acquisition(acquisition)
                    .effects(effects)
                    .conditions(conditions)
                    .resonance(readResonance(yaml, rel, issues))
                    .sourceFile(rel)
                    .build();
        } catch (RuntimeException exception) {
            issues.add(Issue.error(rel, null, "构建附魔定义失败: " + describe(exception)));
            return null;
        }

        validatePlaceholders(definition, rel, issues);
        validateEffects(definition, yaml, rel, issues);
        validateTopLevelConditions(definition, yaml, rel, issues);

        if (definition.effects().isEmpty()) {
            issues.add(Issue.warning(rel, "effects", "没有配置任何效果，该附魔不会产生行为"));
        }
        if (definition.targets().isEmpty()) {
            issues.add(Issue.warning(rel, "targets", "没有可用目标，将退化为默认武器（剑与斧）"));
        }

        return new ParsedFile(definition, readAliases(yaml, rel, issues));
    }

    /** R9 accepts only bounded damage on the original melee event; no lasting effect. */
    private ResonanceConfig readResonance(YamlConfiguration yaml, String rel, List<Issue> issues) {
        if (!yaml.contains("resonance")) return null;
        ConfigurationSection section = yaml.getConfigurationSection("resonance");
        if (section == null) {
            issues.add(Issue.error(rel, "resonance", "resonance must be a mapping"));
            return null;
        }
        for (String key : section.getKeys(false)) {
            if (!Set.of("enabled", "requirements", "effect").contains(key))
                issues.add(Issue.error(rel, "resonance." + key, "unknown resonance field"));
        }
        Object rawEnabled = section.get("enabled");
        if (rawEnabled != null && !(rawEnabled instanceof Boolean))
            issues.add(Issue.error(rel, "resonance.enabled", "enabled must be a boolean"));
        boolean enabled = Boolean.TRUE.equals(rawEnabled);
        Object rawRequirements = section.get("requirements");
        List<ResonanceConfig.Requirement> requirements = new ArrayList<>();
        if (!(rawRequirements instanceof List<?> list) || list.size() != 2) {
            issues.add(Issue.error(rel, "resonance.requirements", "exactly two requirements are required"));
        } else {
            for (int i = 0; i < list.size(); i++) {
                String path = "resonance.requirements[" + i + "]";
                if (!(list.get(i) instanceof Map<?, ?> map)) {
                    issues.add(Issue.error(rel, path, "requirement must be a mapping"));
                    continue;
                }
                if (map.size() != 2 || !map.containsKey("id") || !map.containsKey("level"))
                    issues.add(Issue.error(rel, path, "requirement must contain only id and level"));
                Object rawId = map.get("id"), rawLevel = map.get("level");
                String id = rawId instanceof String s ? s.trim().toLowerCase(Locale.ROOT) : "";
                if (!ID_PATTERN.matcher(id).matches() || !(rawLevel instanceof Integer level) || level < 1 || level > 255) {
                    issues.add(Issue.error(rel, path, "invalid id or level (1-255)"));
                    continue;
                }
                requirements.add(new ResonanceConfig.Requirement(id, (Integer) rawLevel));
            }
        }
        Object rawEffect = section.get("effect");
        EffectConfig effect = null;
        if (rawEffect instanceof ConfigurationSection effectSection) rawEffect = effectSection.getValues(false);
        if (rawEffect instanceof Map<?, ?> map) effect = readEffect(map, "resonance.effect", rel, issues);
        else issues.add(Issue.error(rel, "resonance.effect", "effect must be a mapping"));
        if (effect != null) {
            Map<String, Object> args = effect.args();
            Object amount = args.get("amount");
            if (!effect.id().equals("damage_add") || !effect.externalTriggers().isEmpty() || (effect.triggers().size() != 1 || !Set.of(Trigger.MELEE_ATTACK, Trigger.PROJECTILE_HIT).contains(effect.triggers().getFirst()))
                    || !effect.conditions().isEmpty() || effect.hasCooldown() || effect.delayTicks() != 0
                    || !(amount instanceof Number number) || !Double.isFinite(number.doubleValue())
                    || number.doubleValue() <= 0 || number.doubleValue() > 4
                    || !args.keySet().equals(Set.of("amount"))) {
                issues.add(Issue.error(rel, "resonance.effect", "only immediate damage_add with one trigger (melee_attack or projectile_hit) and numeric amount (0,4] is supported"));
            }
        }
        return new ResonanceConfig(enabled, requirements, effect);
    }

    private void validateResonanceReferences(Map<String, EnchantDefinition> definitions, Map<String, String> aliases,
                                             Map<String, String> files, List<Issue> issues) {
        for (EnchantDefinition definition : definitions.values()) {
            ResonanceConfig resonance = definition.resonance();
            if (resonance == null) continue;
            Set<String> unique = new java.util.HashSet<>();
            for (int i = 0; i < resonance.requirements().size(); i++) {
                var requirement = resonance.requirements().get(i);
                String canonical = aliases.getOrDefault(requirement.id(), requirement.id());
                EnchantDefinition target = definitions.get(canonical);
                String path = "resonance.requirements[" + i + "]";
                if (target == null) issues.add(Issue.error(files.get(definition.id()), path + ".id", "unknown enchant: " + requirement.id()));
                else if (requirement.level() > target.maxLevel()) issues.add(Issue.error(files.get(definition.id()), path + ".level", "level exceeds enchant maximum"));
                if (!unique.add(canonical)) issues.add(Issue.error(files.get(definition.id()), path + ".id", "requirements must refer to different enchants"));
            }
        }
    }

    private YamlConfiguration readYaml(File file, String rel, List<Issue> issues, String capturedInput) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            String input = capturedInput == null ? Files.readString(file.toPath()) : capturedInput;
            // Bukkit drops explicit YAML nulls. Inspect the original top-level node to
            // distinguish a missing version (legacy v1) from an invalid null value.
            if (new Yaml().compose(new StringReader(input)) instanceof MappingNode root) {
                int versions = 0;
                for (var entry : root.getValue()) {
                    if (entry.getKeyNode() instanceof ScalarNode key
                            && Tag.STR.equals(key.getTag()) && "schema-version".equals(key.getValue())) {
                        if (++versions > 1 || !(entry.getValueNode() instanceof ScalarNode value)
                                || !Tag.INT.equals(value.getTag()) || !"1".equals(value.getValue())) {
                            issues.add(Issue.error(rel, "schema-version", "must be specified once as the integer 1"));
                            return null;
                        }
                    }
                }
            }
            yaml.loadFromString(input);
            return yaml;
        } catch (InvalidConfigurationException | org.yaml.snakeyaml.error.YAMLException exception) {
            issues.add(Issue.error(rel, null, "YAML 语法错误: " + firstLine(exception.getMessage())));
            return null;
        } catch (IOException exception) {
            issues.add(Issue.error(rel, null, "无法读取文件: " + describe(exception)));
            return null;
        }
    }

    private int readMaxLevel(YamlConfiguration yaml, String rel, List<Issue> issues) {
        Object raw = yaml.get("max-level");
        if (raw == null) {
            return 1;
        }
        if (raw instanceof Integer value) {
            if (value < 1 || value > 255) {
                issues.add(Issue.error(rel, "max-level", "max-level 必须在 1–255 之间，当前为 " + value));
                return 1;
            }
            return value;
        }
        issues.add(Issue.error(rel, "max-level", "max-level 必须是整数，当前为 " + raw + "（" + typeName(raw) + "）"));
        return 1;
    }

    private Rarity readRarity(YamlConfiguration yaml, Map<String, Rarity> rarities, Rarity fallback,
                              String rel, List<Issue> issues) {
        String raw = yaml.getString("rarity", "common");
        String key = raw == null ? "common" : raw.trim().toLowerCase(Locale.ROOT);
        Rarity rarity = rarities == null ? null : rarities.get(key);
        if (rarity == null) {
            issues.add(Issue.warning(rel, "rarity", "未知稀有度 '" + raw + "'，已回退到 "
                    + fallback.id() + "；可选: " + (rarities == null ? "" : String.join(", ", rarities.keySet()))));
            return fallback;
        }
        return rarity;
    }

    private EnchantDefinition.Type readType(YamlConfiguration yaml, String rel, List<Issue> issues) {
        String raw = yaml.getString("type", "normal");
        String key = raw == null ? "normal" : raw.trim().toLowerCase(Locale.ROOT);
        if (!key.equals("normal") && !key.equals("special") && !key.equals("curse")) {
            issues.add(Issue.warning(rel, "type", "未知类型 '" + raw + "'，已回退到 normal"));
        }
        return EnchantDefinition.Type.parse(key);
    }

    private Set<org.bukkit.Material> readTargets(YamlConfiguration yaml, String rel, List<Issue> issues) {
        List<String> entries = yaml.getStringList("targets");
        EnchantTargets.ParsedTargets parsed = EnchantTargets.parseDetailed(entries);
        for (String unknown : parsed.unknown()) {
            issues.add(Issue.error(rel, "targets", "无法识别的目标 '" + unknown
                    + "'；可用类别: SWORD/AXE/PICKAXE/SHOVEL/HOE/HELMET/CHESTPLATE/LEGGINGS/BOOTS/"
                    + "WEAPON/ARMOR/TOOL/RANGED/ALL/BOW/CROSSBOW/TRIDENT/MACE/SHIELD/ELYTRA/FISHING_ROD，"
                    + "或原版 Material 名"));
        }
        if (!entries.isEmpty() && parsed.materials().isEmpty()) {
            issues.add(Issue.error(rel, "targets", "没有任何可识别的目标，配置将不会生效"));
        }
        return parsed.materials();
    }

    private Map<String, String> readPlaceholders(YamlConfiguration yaml, String rel, List<Issue> issues) {
        Map<String, String> placeholders = new LinkedHashMap<>();
        ConfigurationSection section = yaml.getConfigurationSection("placeholder");
        if (section == null) {
            if (yaml.get("placeholder") != null) {
                issues.add(Issue.error(rel, "placeholder", "placeholder 必须是键值映射"));
            }
            return placeholders;
        }
        for (String key : section.getKeys(false)) {
            String name = key.toLowerCase(Locale.ROOT);
            if (!VARIABLE_PATTERN.matcher(name).matches()) {
                issues.add(Issue.error(rel, "placeholder." + key, "变量名只能包含字母、数字与下划线"));
                continue;
            }
            Object value = section.get(key);
            if (value instanceof Number number) {
                placeholders.put(name, String.valueOf(number.doubleValue()));
            } else if (value instanceof String text && !text.isBlank()) {
                placeholders.put(name, text.trim());
            } else {
                issues.add(Issue.error(rel, "placeholder." + key, "变量值必须是数字或表达式字符串"));
            }
        }
        return placeholders;
    }

    private List<String> readAliases(YamlConfiguration yaml, String rel, List<Issue> issues) {
        List<String> result = new ArrayList<>();
        for (String raw : yaml.getStringList("aliases")) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String alias = raw.trim().toLowerCase(Locale.ROOT);
            if (!ID_PATTERN.matcher(alias).matches()) {
                issues.add(Issue.error(rel, "aliases", "别名只能包含小写字母、数字、下划线与短横线: " + raw));
                continue;
            }
            result.add(alias);
        }
        return result;
    }

    private List<EffectConfig> readEffects(YamlConfiguration yaml, String rel, List<Issue> issues) {
        List<EffectConfig> effects = new ArrayList<>();
        Object raw = yaml.get("effects");
        if (raw == null) {
            return effects;
        }
        if (!(raw instanceof List<?> list)) {
            issues.add(Issue.error(rel, "effects", "effects 必须是列表"));
            return effects;
        }

        int index = 0;
        for (Object element : list) {
            String path = "effects[" + index++ + "]";
            if (!(element instanceof Map<?, ?> map)) {
                issues.add(Issue.error(rel, path, "每个效果必须是映射（id + 参数），当前为 " + typeName(element)));
                continue;
            }
            EffectConfig effect = readEffect(map, path, rel, issues);
            if (effect != null) {
                effects.add(effect);
            }
        }
        int totalDelay = 0;
        boolean delayed = false;
        Set<String> eventEffects = Set.of("damage_multiplier", "damage_add", "damage_reduction", "absorb", "life_steal", "xp", "drop_multiplier", "durability", "repair_item", "harvest_bonus", "harvest_gather", "mend_efficiency", "food_bonus", "shot_velocity", "natural_heal_bonus", "sprint_exhaustion", "shield_disable_reduce", "rewind_damage");
        for (int i = 0; i < effects.size(); i++) {
            EffectConfig effect = effects.get(i);
            totalDelay += effect.delayTicks();
            if (effect.id().equals("rewind_damage") && !effect.triggers().equals(java.util.List.of(Trigger.TAKE_DAMAGE)))
                issues.add(Issue.error(rel, "effects[" + i + "].triggers", "rewind_damage requires take_damage"));
            delayed |= effect.delayTicks() > 0;
            if (totalDelay > 200) issues.add(Issue.error(rel, "effects[" + i + "].delay-ticks", "total delay exceeds 200 ticks"));
            if ((!effect.externalTriggers().isEmpty() || effect.triggers().stream().anyMatch(Trigger::hasNoNativeEvent)) && (eventEffects.contains(effect.id())
                    || effect.conditions().stream().anyMatch(c -> c.containsAny(EVENT_CONDITIONS)))) {
                issues.add(Issue.error(rel, "effects[" + i + "]", "External and eventless triggers do not have a native Minecraft event"));
            }
            if (delayed && eventEffects.contains(effect.id()))
                issues.add(Issue.error(rel, "effects[" + i + "].id", "effect requires the original event after delay"));
            if (delayed && effect.conditions().stream().anyMatch(c -> c.containsAny(EVENT_CONDITIONS)))
                issues.add(Issue.error(rel, "effects[" + i + "].conditions", "condition requires the original event after delay"));
        }
        return effects;
    }

    private EffectConfig readEffect(Map<?, ?> raw, String path, String rel, List<Issue> issues) {
        String effectId = asString(raw.get("id")).trim().toLowerCase(Locale.ROOT);
        if (effectId.isEmpty()) {
            issues.add(Issue.error(rel, path + ".id", "效果缺少 id"));
            return null;
        }
        if (EffectRegistry.get(effectId) == null) {
            if (com.silverenchant.api.OwnedExtensions.isReference(effectId)) {
                issues.add(Issue.warning(rel, path + ".id", "Optional effect unavailable: " + effectId + "; enchantment will be inactive"));
            } else {
                issues.add(Issue.error(rel, path + ".id", "未知效果 '" + effectId + "'；可用: "
                        + String.join(", ", new TreeSet<>(EffectRegistry.ids()))));
                return null;
            }
        }

        List<Trigger> triggers = new ArrayList<>();
        List<String> externalTriggers = new ArrayList<>();
        Object rawTriggers = raw.get("triggers");
        if (rawTriggers instanceof List<?> list) {
            for (Object element : list) {
                String candidate = String.valueOf(element).trim();
                if (com.silverenchant.api.OwnedExtensions.isReference(candidate)) {
                    if (externalTriggers.contains(candidate)) {
                        issues.add(Issue.warning(rel, path + ".triggers", "Duplicate trigger: " + candidate));
                    } else {
                        externalTriggers.add(candidate);
                        if (!com.silverenchant.api.OwnedExtensions.hasTrigger(candidate)) {
                            issues.add(Issue.warning(rel, path + ".triggers", "Optional trigger unavailable: " + candidate));
                        }
                    }
                    continue;
                }
                Trigger trigger = Trigger.parse(candidate);
                if (trigger == null) {
                    issues.add(Issue.error(rel, path + ".triggers", "未知触发器 '" + element
                            + "'；可用: melee_attack, projectile_hit, take_damage, kill_entity, "
                            + "block_break, item_damage, fall_damage, fish_catch, drowning_damage, fire_damage, poison_damage, block_harvest, glide_start, glide_end, mend, food_restore, consume, riptide, bow_release, shear, swap_shield_in, totem_revive, wither_damage, world_entry, swim_start, block_place, natural_heal, sprint_exhaust, water_fill, berry_pick, freeze_damage, shield_disable, pearl_arrival, bed_rest, shield_break, sonic_damage, explosion_damage"));
                } else if (triggers.contains(trigger)) {
                    issues.add(Issue.warning(rel, path + ".triggers", "触发器重复: " + trigger.id()));
                } else {
                    triggers.add(trigger);
                }
            }
        } else if (rawTriggers != null) {
            issues.add(Issue.error(rel, path + ".triggers", "triggers 必须是列表"));
        }

        Map<String, Object> args = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            String key = String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT);
            if (EFFECT_META_KEYS.contains(key)) {
                continue;
            }
            if (entry.getValue() == null) {
                issues.add(Issue.error(rel, path + "." + key, "参数没有值（写了键但没写内容）"));
                continue;
            }
            args.put(key, entry.getValue());
        }

        List<ConditionConfig> conditions = readConditions(raw.get("conditions"), path + ".conditions", rel, issues);

        String cooldown = null;
        Object rawCooldown = metaValue(raw, "cooldown");
        if (rawCooldown instanceof Number || rawCooldown instanceof String) {
            String text = String.valueOf(rawCooldown).trim();
            if (text.isEmpty()) {
                issues.add(Issue.error(rel, path + ".cooldown",
                        "cooldown 不能为空（不需要冷却请删掉该键）"));
            } else {
                cooldown = text;
            }
        } else if (rawCooldown != null) {
            issues.add(Issue.error(rel, path + ".cooldown",
                    "cooldown 必须是秒数或表达式，当前为 " + typeName(rawCooldown)));
        }

        Scope cooldownScope = Scope.PLAYER;
        Object rawScope = metaValue(raw, "cooldown-scope");
        if (rawScope != null) {
            Scope parsed = Scope.parse(String.valueOf(rawScope));
            if (parsed == null) {
                issues.add(Issue.error(rel, path + ".cooldown-scope",
                        "cooldown-scope 只能是 player / item / target / pair，当前为 " + rawScope));
            } else {
                cooldownScope = parsed;
            }
        }

        int delayTicks = 0;
        Object rawDelay = metaValue(raw, "delay-ticks");
        if (rawDelay != null || raw.keySet().stream().anyMatch(key -> "delay-ticks".equalsIgnoreCase(String.valueOf(key)))) {
            if (!(rawDelay instanceof Integer) || ((Integer) rawDelay) < 1 || ((Integer) rawDelay) > 200)
                issues.add(Issue.error(rel, path + ".delay-ticks", "delay-ticks must be an integer from 1 to 200"));
            else delayTicks = (Integer) rawDelay;
        }
        return new EffectConfig(effectId, List.copyOf(triggers), conditions, Map.copyOf(args),
                cooldown, cooldownScope, delayTicks, externalTriggers);
    }

    private static final Set<String> EVENT_CONDITIONS = Set.of("block-type", "mature-crop",
            "projectile-damage", "fish-material", "consume-material", "water-bottle", "draw-force", "shot-ammo");
    private static final int MAX_CONDITION_DEPTH = 8;
    private static final int MAX_CONDITION_NODES = 128;

    private List<ConditionConfig> readConditions(Object raw, String path, String rel, List<Issue> issues) {
        return readConditions(raw, path, rel, issues, 0, new int[1]);
    }

    private List<ConditionConfig> readConditions(Object raw, String path, String rel, List<Issue> issues,
                                                 int depth, int[] nodes) {
        List<ConditionConfig> result = new ArrayList<>();
        if (raw == null) {
            return result;
        }
        if (!(raw instanceof List<?> list)) {
            issues.add(Issue.error(rel, path, "conditions 必须是列表"));
            return result;
        }

        int index = 0;
        for (Object element : list) {
            String elementPath = path + "[" + index++ + "]";
            if (++nodes[0] > MAX_CONDITION_NODES || depth >= MAX_CONDITION_DEPTH) {
                issues.add(Issue.error(rel, elementPath, "condition tree exceeds depth 8 or 128 nodes"));
                break;
            }
            if (element instanceof Map<?, ?> group) {
                String operator = group.keySet().stream().filter(key -> key instanceof String id
                        && ConditionConfig.isGroup(id)).map(String.class::cast).findFirst().orElse(null);
                if (operator != null) {
                    String groupPath = elementPath + "." + operator;
                    if (group.size() != 1 || !(group.get(operator) instanceof List<?> children)
                            || children.isEmpty() || ("not".equals(operator) && children.size() != 1)) {
                        issues.add(Issue.error(rel, groupPath,
                                "all/any need a nonempty list; not needs exactly one condition; no extra keys"));
                        continue;
                    }
                    List<ConditionConfig> parsed = readConditions(children, groupPath, rel, issues, depth + 1, nodes);
                    if (parsed.size() == children.size()) {
                        result.add(new ConditionConfig(operator, false, Map.of(), parsed));
                    }
                    continue;
                }
            }
            if (element instanceof String text) {
                String id = text.trim().toLowerCase(Locale.ROOT);
                if (!checkConditionId(id, elementPath, rel, issues)) {
                    continue;
                }
                if ("standing_on".equals(id)) {
                    issues.add(Issue.error(rel, elementPath + ".blocks", "Expected a list of 1 to 64 block IDs"));
                    continue;
                }
                result.add(ConditionConfig.of(id));
                continue;
            }
            if (!(element instanceof Map<?, ?> map)) {
                issues.add(Issue.error(rel, elementPath, "条件必须是 id 字符串或映射，当前为 " + typeName(element)));
                continue;
            }
            boolean hasNull = false;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getValue() == null) {
                    issues.add(Issue.error(rel, elementPath + "." + entry.getKey(), "参数没有值（写了键但没写内容）"));
                    hasNull = true;
                }
            }
            if (hasNull) {
                continue;
            }
            ConditionConfig config = ConditionConfig.of(map);
            if (!checkConditionId(config.id(), elementPath, rel, issues)) {
                continue;
            }
            Object invert = map.get("invert");
            if (invert != null && !(invert instanceof Boolean)) {
                issues.add(Issue.warning(rel, elementPath + ".invert", "invert 应为 true/false，当前为 " + invert));
            }
            result.add(config);
        }
        return result;
    }

    private boolean checkConditionId(String id, String path, String rel, List<Issue> issues) {
        if (id.isEmpty()) {
            issues.add(Issue.error(rel, path + ".id", "条件缺少 id"));
            return false;
        }
        if (com.silverenchant.condition.ConditionRegistry.get(id) == null) {
            if (com.silverenchant.api.OwnedExtensions.isReference(id)) {
                issues.add(Issue.warning(rel, path + ".id", "Optional condition unavailable: " + id + "; enchantment will be inactive"));
            } else {
                issues.add(Issue.error(rel, path + ".id", "未知条件 '" + id + "'；可用: "
                        + String.join(", ", new TreeSet<>(com.silverenchant.condition.ConditionRegistry.ids()))));
                return false;
            }
        }
        return true;
    }

    private EnchantDefinition.Acquisition readAcquisition(ConfigurationSection section, Rarity rarity,
                                                          int maxLevel, String rel, List<Issue> issues) {
        if (section == null) {
            return EnchantDefinition.Acquisition.defaults();
        }
        double defaultWeight = Math.max(1, rarity.weight());
        return new EnchantDefinition.Acquisition(
                readSource(section, "enchanting-table", "acquisition.enchanting-table",
                        defaultWeight, 0, maxLevel, rel, issues),
                readSource(section, "villager", "acquisition.villager",
                        defaultWeight, 20, maxLevel, rel, issues),
                readSource(section, "loot", "acquisition.loot",
                        defaultWeight, 0, maxLevel, rel, issues),
                readBoolean(section, "anvil", true, rel, issues, "acquisition.anvil"),
                readBoolean(section, "book", true, rel, issues, "acquisition.book")
        );
    }

    private EnchantDefinition.Source readSource(ConfigurationSection root, String key, String path,
                                                double defaultWeight, int defaultPrice, int maxLevel,
                                                String rel, List<Issue> issues) {
        ConfigurationSection section = root.getConfigurationSection(key);
        if (section == null) {
            return EnchantDefinition.Source.disabled();
        }

        Object rawWeight = section.get("weight");
        double weight = rawWeight == null ? defaultWeight : number(rawWeight, defaultWeight);
        if (rawWeight != null && !(rawWeight instanceof Number)) {
            issues.add(Issue.error(rel, path + ".weight", "weight 必须是数字，当前为 " + rawWeight));
        }
        if (weight < 0) {
            issues.add(Issue.error(rel, path + ".weight", "weight 不能为负数: " + weight));
            weight = 0;
        }

        int minLevel = integer(section, "min-level", 1, path + ".min-level", rel, issues);
        int maxSourceLevel = integer(section, "max-level", 1, path + ".max-level", rel, issues);
        int price = integer(section, "price", defaultPrice, path + ".price", rel, issues);

        if (minLevel < 1) {
            issues.add(Issue.error(rel, path + ".min-level", "min-level 至少为 1: " + minLevel));
        }
        if (maxSourceLevel < minLevel) {
            issues.add(Issue.error(rel, path + ".max-level", "max-level(" + maxSourceLevel
                    + ") 小于 min-level(" + minLevel + ")"));
        }
        if (maxSourceLevel > maxLevel) {
            issues.add(Issue.warning(rel, path + ".max-level", "渠道最高等级 " + maxSourceLevel
                    + " 超过附魔 max-level " + maxLevel + "，实际会被截断"));
        }
        if (key.equals("villager") && price < 1) {
            issues.add(Issue.warning(rel, path + ".price", "村民交易价格应大于 0，当前为 " + price));
        }

        return new EnchantDefinition.Source(
                readBoolean(section, "enabled", true, rel, issues, path + ".enabled"),
                weight,
                Math.max(1, minLevel),
                Math.max(1, maxSourceLevel),
                Math.max(1, price));
    }

    // ------------------------------------------------------------------
    // 表达式与参数校验
    // ------------------------------------------------------------------

    private void validatePlaceholders(EnchantDefinition definition, String rel, List<Issue> issues) {
        for (String key : definition.placeholders().keySet()) {
            for (int level : levels(definition.maxLevel())) {
                try {
                    double value = definition.placeholderValue(key, level);
                    if (!Double.isFinite(value)) {
                        issues.add(Issue.error(rel, "placeholder." + key, "第 " + level
                                + " 级计算结果不是有限数值: " + value));
                        break;
                    }
                } catch (RuntimeException exception) {
                    issues.add(Issue.error(rel, "placeholder." + key, "第 " + level
                            + " 级无法求值: " + describe(exception)));
                    break;
                }
            }
        }
    }

    private void validateEffects(EnchantDefinition definition, YamlConfiguration yaml, String rel,
                                 List<Issue> issues) {
        Object raw = yaml.get("effects");
        if (!(raw instanceof List<?> list)) {
            return;
        }
        int index = 0;
        Set<String> localNames = new java.util.HashSet<>();
        for (Object element : list) {
            String path = "effects[" + index++ + "]";
            if (!(element instanceof Map<?, ?> map)) {
                continue;
            }
            String effectId = asString(map.get("id")).trim().toLowerCase(Locale.ROOT);
            if (effectId.isEmpty() || !ArgSchemas.knowsEffect(effectId)) {
                continue;
            }
            Map<String, Object> effectArgs = argsOf(map, EFFECT_META_KEYS);
            Map<String, ArgSchemas.Kind> schema = ArgSchemas.effect(effectId);
            if (effectId.equals("set_local")) {
                Object name = effectArgs.get("name");
                if (!(name instanceof String text) || !text.matches("[a-z][a-z0-9_]{0,47}")) {
                    issues.add(Issue.error(rel, path + ".name", "Expected a lowercase local variable name"));
                } else if (definition.variables(1).containsKey("local_" + text)) {
                    issues.add(Issue.error(rel, path + ".name", "Local name collides with an enchantment placeholder"));
                } else {
                    localNames.add(text);
                }
                if (!effectArgs.containsKey("value")) {
                    issues.add(Issue.error(rel, path + ".value", "A numeric value is required"));
                }
            } else if (effectId.equals("heal")) {
                String name = com.silverenchant.effect.Args.localReference(effectArgs.get("amount"));
                if (name != null && localNames.contains(name)) {
                    effectArgs = new java.util.HashMap<>(effectArgs);
                    effectArgs.remove("amount");
                }
            }
            validateArgs(schema, effectArgs, definition, rel, path, issues);
            validateTargetArgs(schema, effectArgs, definition, rel, path, issues);
            validateCooldown(metaValue(map, "cooldown"), definition, rel, path + ".cooldown", issues);
            validateConditionArgs(map.get("conditions"), path + ".conditions", definition, rel, issues);
        }
    }

    private void validateTopLevelConditions(EnchantDefinition definition, YamlConfiguration yaml, String rel,
                                            List<Issue> issues) {
        validateConditionArgs(yaml.get("conditions"), "conditions", definition, rel, issues);
    }

    private void validateConditionArgs(Object raw, String path, EnchantDefinition definition, String rel,
                                       List<Issue> issues) {
        validateConditionArgs(raw, path, definition, rel, issues, 0, new int[1]);
    }

    private void validateConditionArgs(Object raw, String path, EnchantDefinition definition, String rel,
                                       List<Issue> issues, int depth, int[] nodes) {
        if (depth >= MAX_CONDITION_DEPTH || !(raw instanceof List<?> list)) {
            return;
        }
        int index = 0;
        for (Object element : list) {
            if (++nodes[0] > MAX_CONDITION_NODES) return;
            String elementPath = path + "[" + index++ + "]";
            if (!(element instanceof Map<?, ?> map)) {
                continue;
            }
            if (map.size() == 1 && map.keySet().iterator().next() instanceof String operator
                    && ConditionConfig.isGroup(operator)) {
                validateConditionArgs(map.get(operator), elementPath + "." + operator,
                        definition, rel, issues, depth + 1, nodes);
                continue;
            }
            String conditionId = asString(map.get("id")).trim().toLowerCase(Locale.ROOT);
            if (conditionId.isEmpty() || !ArgSchemas.knowsCondition(conditionId)) {
                continue;
            }
            if ("standing_on".equals(conditionId)) {
                Object rawBlocks = map.get("blocks");
                String blocksPath = elementPath + ".blocks";
                if (!(rawBlocks instanceof List<?> blocks) || blocks.isEmpty() || blocks.size() > 64) {
                    issues.add(Issue.error(rel, blocksPath, "Expected a list of 1 to 64 block IDs"));
                } else {
                    for (int i = 0; i < blocks.size(); i++) {
                        if (!(blocks.get(i) instanceof String id)
                                || com.silverenchant.condition.impl.StandingOnCondition.block(id) == null) {
                            issues.add(Issue.error(rel, blocksPath + "[" + i + "]", "Expected a non-air block material"));
                        }
                    }
                }
            }
            if ("biome".equals(conditionId)) {
                Object rawBiomes = map.get("biomes");
                String biomePath = elementPath + ".biomes";
                if (!(rawBiomes instanceof List<?> biomes) || biomes.isEmpty() || biomes.size() > 64) {
                    issues.add(Issue.error(rel, biomePath, "Expected a list of 1 to 64 biome IDs"));
                } else {
                    for (int i = 0; i < biomes.size(); i++) {
                        var key = biomes.get(i) instanceof String name
                                ? com.silverenchant.condition.impl.BiomeCondition.key(name) : null;
                        if (key == null || org.bukkit.Registry.BIOME.get(key) == null) {
                            issues.add(Issue.error(rel, biomePath + "[" + i + "]", "Unknown or malformed biome ID"));
                        }
                    }
                }
            }

            validateArgs(ArgSchemas.condition(conditionId), argsOf(map, CONDITION_META_KEYS),
                    definition, rel, elementPath, issues);
        }
    }

    private void validateArgs(Map<String, ArgSchemas.Kind> schema, Map<String, Object> args,
                              EnchantDefinition definition, String rel, String path, List<Issue> issues) {
        for (Map.Entry<String, Object> entry : args.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            ArgSchemas.Kind kind = schema.get(key);
            String argPath = path + "." + key;
            if (kind == null) {
                issues.add(Issue.warning(rel, argPath, "未知参数（会被忽略）；可用: "
                        + (schema.isEmpty() ? "<无>" : String.join(", ", new TreeSet<>(schema.keySet())))));
                continue;
            }
            switch (kind) {
                case NUMBER -> validateNumber(value, definition, rel, argPath, issues);
                case BOOL -> validateBoolean(value, rel, argPath, issues);
                case TEXT -> {
                    if (value instanceof List<?> || value instanceof Map<?, ?>) {
                        issues.add(Issue.error(rel, argPath, "参数应为文本，实际是 " + typeName(value)));
                    }
                }
                case LIST -> {
                    if (value instanceof Map<?, ?>) {
                        issues.add(Issue.error(rel, argPath, "参数应为列表，实际是映射"));
                    }
                }
                case SCOPE -> {
                    if (Scope.parse(value == null ? null : String.valueOf(value)) == null) {
                        issues.add(Issue.error(rel, argPath,
                                "作用域只能是 player / item / target / pair，当前为 " + value));
                    }
                }
                case SELECTOR -> {
                    if (TargetKind.parse(textOf(value)) == null) {
                        issues.add(Issue.error(rel, argPath, "目标只能是 "
                                + String.join(" / ", TargetKind.names()) + "，当前为 " + value));
                    }
                }
                case FACTION -> {
                    if (Faction.parse(textOf(value)) == null) {
                        issues.add(Issue.error(rel, argPath, "阵营只能是 "
                                + String.join(" / ", Faction.names()) + "，当前为 " + value));
                    }
                }
                case SORT -> {
                    if (TargetOrder.parse(textOf(value)) == null) {
                        issues.add(Issue.error(rel, argPath, "排序只能是 "
                                + String.join(" / ", TargetOrder.names()) + "，当前为 " + value));
                    }
                }
                case ENTITY_TYPES -> validateEntityTypes(value, rel, argPath, issues);
            }
        }
    }

    private void validateNumber(Object value, EnchantDefinition definition, String rel, String path,
                                List<Issue> issues) {
        if (value instanceof Number number) {
            if (!Double.isFinite(number.doubleValue())) {
                issues.add(Issue.error(rel, path, "数值不能是 NaN / Infinity"));
            }
            return;
        }
        if (!(value instanceof String text)) {
            issues.add(Issue.error(rel, path, "参数应为数值或表达式，实际是 " + typeName(value)));
            return;
        }
        String expression = text.trim();
        if (expression.isEmpty()) {
            issues.add(Issue.error(rel, path, "参数不能为空字符串"));
            return;
        }
        if (!ExpressionProbe.looksNumeric(expression)) {
            issues.add(Issue.error(rel, path, "参数应为数值或表达式，实际是文本 '" + expression + "'"));
            return;
        }
        for (int level : levels(definition.maxLevel())) {
            try {
                double result = definition.evaluate(expression, level);
                if (!Double.isFinite(result)) {
                    issues.add(Issue.error(rel, path, "第 " + level + " 级计算结果不是有限数值: "
                            + result + "（表达式 '" + expression + "'）"));
                    return;
                }
            } catch (RuntimeException exception) {
                issues.add(Issue.error(rel, path, "表达式 '" + expression + "' 无法求值（第 "
                        + level + " 级）: " + describe(exception)));
                return;
            }
        }
    }

    /**
     * 冷却：秒数或表达式，必须是非负有限值。0 表示没有冷却（等价于不写）。
     */
    private void validateCooldown(Object value, EnchantDefinition definition, String rel, String path,
                                  List<Issue> issues) {
        if (value == null) {
            return;
        }
        if (value instanceof Number number) {
            double seconds = number.doubleValue();
            if (!Double.isFinite(seconds) || seconds < 0) {
                issues.add(Issue.error(rel, path, "冷却必须是 >= 0 的有限秒数，当前为 " + value));
            }
            return;
        }
        if (!(value instanceof String text)) {
            return; // 类型错误在 readEffect 里已经报过
        }
        String expression = text.trim();
        if (expression.isEmpty()) {
            return; // 空值在 readEffect 里已经报过
        }
        if (!ExpressionProbe.looksNumeric(expression)) {
            issues.add(Issue.error(rel, path, "冷却应为秒数或数值表达式，当前为 '" + expression + "'"));
            return;
        }
        for (int level : levels(definition.maxLevel())) {
            try {
                double seconds = definition.evaluate(expression, level);
                if (!Double.isFinite(seconds) || seconds < 0) {
                    issues.add(Issue.error(rel, path, "第 " + level + " 级冷却不是 >= 0 的有限秒数: "
                            + seconds + "（表达式 '" + expression + "'）"));
                    return;
                }
            } catch (RuntimeException exception) {
                issues.add(Issue.error(rel, path, "冷却表达式 '" + expression + "' 无法求值（第 "
                        + level + " 级）: " + describe(exception)));
                return;
            }
        }
    }

    /** 目标参数的取值范围（半径与数量上限），越界在加载期就报出来。 */
    private void validateTargetArgs(Map<String, ArgSchemas.Kind> schema, Map<String, Object> args,
                                    EnchantDefinition definition, String rel, String path,
                                    List<Issue> issues) {
        if (!schema.containsKey("target")) {
            return;
        }
        if (args.containsKey("radius")) {
            checkRange(args.get("radius"), definition, rel, path + ".radius", "半径",
                    TargetSpec.MIN_RADIUS, TargetSpec.MAX_RADIUS, issues);
        }
        if (args.containsKey("limit")) {
            checkRange(args.get("limit"), definition, rel, path + ".limit", "数量上限",
                    0, TargetSpec.MAX_LIMIT, issues);
        }
    }

    private void checkRange(Object value, EnchantDefinition definition, String rel, String path,
                            String label, double min, double max, List<Issue> issues) {
        if (value instanceof Number number) {
            reportRange(number.doubleValue(), rel, path, label, min, max, issues);
            return;
        }
        if (!(value instanceof String text)) {
            return; // 类型错误在 validateArgs 里已经报过
        }
        String expression = text.trim();
        if (expression.isEmpty() || !ExpressionProbe.looksNumeric(expression)) {
            return; // 语法错误同样由 validateNumber 负责
        }
        for (int level : levels(definition.maxLevel())) {
            try {
                reportRange(definition.evaluate(expression, level), rel, path, label, min, max, issues);
            } catch (RuntimeException ignored) {
                return;
            }
        }
    }

    private void reportRange(double value, String rel, String path, String label,
                             double min, double max, List<Issue> issues) {
        if (!Double.isFinite(value) || value < min || value > max) {
            issues.add(Issue.error(rel, path, label + "必须在 " + trimNumber(min) + " ~ "
                    + trimNumber(max) + " 之间，当前为 " + value));
        }
    }

    private static String trimNumber(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    /** 实体类型白名单：逐个对照 {@code EntityType} 校验，写错名字在加载期就报。 */
    private void validateEntityTypes(Object value, String rel, String path, List<Issue> issues) {
        List<?> entries;
        if (value instanceof List<?> list) {
            entries = list;
        } else if (value instanceof String text) {
            entries = List.of(text.split(","));
        } else if (value instanceof Map<?, ?>) {
            issues.add(Issue.error(rel, path, "types 应为列表，实际是映射"));
            return;
        } else if (value == null) {
            return;
        } else {
            entries = List.of(value);
        }
        if (entries.isEmpty()) {
            issues.add(Issue.warning(rel, path, "types 为空列表，等同于不过滤"));
            return;
        }
        for (int index = 0; index < entries.size(); index++) {
            String raw = textOf(entries.get(index));
            if (raw == null || raw.isBlank()) {
                issues.add(Issue.error(rel, path + "[" + index + "]", "实体类型不能为空"));
                continue;
            }
            if (!TargetTypes.isKnown(raw)) {
                issues.add(Issue.error(rel, path + "[" + index + "]",
                        "未知实体类型 '" + raw.trim() + "'（用 Bukkit 的 EntityType 名，例如 ZOMBIE）"));
            }
        }
    }

    private static String textOf(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private void validateBoolean(Object value, String rel, String path, List<Issue> issues) {
        if (value instanceof Boolean) {
            return;
        }
        if (value instanceof String text
                && (text.equalsIgnoreCase("true") || text.equalsIgnoreCase("false"))) {
            return;
        }
        issues.add(Issue.error(rel, path, "参数应为 true/false，实际是 " + value));
    }

    // ------------------------------------------------------------------
    // 跨文件校验
    // ------------------------------------------------------------------

    private void validateAliasCollisions(Map<String, EnchantDefinition> byId, Map<String, String> aliases,
                                         Map<String, String> idToFile, List<Issue> issues) {
        for (Map.Entry<String, String> entry : aliases.entrySet()) {
            String alias = entry.getKey();
            String owner = entry.getValue();
            EnchantDefinition conflict = byId.get(alias);
            if (conflict != null && !conflict.id().equals(owner)) {
                issues.add(Issue.error(fileOf(owner, idToFile), "aliases", "别名 '" + alias
                        + "' 与附魔 ID '" + conflict.id() + "'（" + fileOf(conflict.id(), idToFile)
                        + "）冲突"));
            }
        }
    }

    private void validateConflicts(Map<String, EnchantDefinition> byId, Map<String, String> aliases,
                                   List<Issue> issues) {
        for (EnchantDefinition definition : byId.values()) {
            for (String conflict : definition.conflicts()) {
                if (conflict.equals(definition.id())) {
                    issues.add(Issue.warning(definition.sourceFile(), "conflicts", "不能与自己互斥，已忽略"));
                    continue;
                }
                if (byId.containsKey(conflict) || aliases.containsKey(conflict)
                        || VANILLA_ENCHANTS.contains(conflict)) {
                    continue;
                }
                issues.add(Issue.warning(definition.sourceFile(), "conflicts",
                        "引用了不存在的附魔 '" + conflict + "'（既不是自定义附魔，也不是原版附魔键名）"));
            }
        }
    }

    private static String fileOf(String id, Map<String, String> idToFile) {
        return idToFile.getOrDefault(id, id);
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    /** 只校验 1 级与最高级：这两处覆盖了 %level% 的极值，避免为每级都求值。 */
    private static int[] levels(int maxLevel) {
        int max = Math.max(1, maxLevel);
        return max == 1 ? new int[]{1} : new int[]{1, max};
    }

    /** 大小写不敏感地读取效果元数据键（cooldown / cooldown-scope 不算效果参数）。 */
    private static Object metaValue(Map<?, ?> raw, String key) {
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            if (String.valueOf(entry.getKey()).equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static Map<String, Object> argsOf(Map<?, ?> raw, Set<String> metaKeys) {
        Map<String, Object> args = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            String key = String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT);
            if (metaKeys.contains(key)) {
                continue;
            }
            args.put(key, entry.getValue());
        }
        return args;
    }

    private static Set<String> lower(List<String> values) {
        Set<String> result = new LinkedHashSet<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                result.add(value.trim().toLowerCase(Locale.ROOT));
            }
        }
        return result;
    }

    private boolean readBoolean(ConfigurationSection section, String key, boolean fallback, String rel,
                                List<Issue> issues) {
        return readBoolean(section, key, fallback, rel, issues, key);
    }

    private boolean readBoolean(ConfigurationSection section, String key, boolean fallback, String rel,
                                List<Issue> issues, String path) {
        Object raw = section.get(key);
        if (raw == null) {
            return fallback;
        }
        if (raw instanceof Boolean value) {
            return value;
        }
        if (raw instanceof String text
                && (text.equalsIgnoreCase("true") || text.equalsIgnoreCase("false"))) {
            return Boolean.parseBoolean(text);
        }
        issues.add(Issue.warning(rel, path, "应为 true/false，当前为 " + raw + "，已使用默认值 " + fallback));
        return fallback;
    }

    private int integer(ConfigurationSection section, String key, int fallback, String path, String rel,
                        List<Issue> issues) {
        Object raw = section.get(key);
        if (raw == null) {
            return fallback;
        }
        if (raw instanceof Integer value) {
            return value;
        }
        issues.add(Issue.error(rel, path, "必须是整数，当前为 " + raw + "（" + typeName(raw) + "）"));
        return fallback;
    }

    private static double number(Object raw, double fallback) {
        if (raw instanceof Number number) {
            return number.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(raw));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private static String asString(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String typeName(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Map<?, ?>) {
            return "映射";
        }
        if (value instanceof List<?>) {
            return "列表";
        }
        if (value instanceof String) {
            return "文本";
        }
        if (value instanceof Boolean) {
            return "布尔值";
        }
        if (value instanceof Number) {
            return "数字";
        }
        return value.getClass().getSimpleName();
    }

    private static String describe(Throwable throwable) {
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }

    private static String firstLine(String message) {
        if (message == null) {
            return "未知错误";
        }
        int index = message.indexOf('\n');
        return index < 0 ? message : message.substring(0, index);
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot <= 0 ? name : name.substring(0, dot);
    }

    private void collectFiles(File directory, List<File> output) {
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                collectFiles(child, output);
            } else if (child.getName().toLowerCase(Locale.ROOT).endsWith(".yml")) {
                output.add(child);
            }
        }
    }

    static String relative(File directory, File file) {
        String base = directory.getAbsolutePath();
        String path = file.getAbsolutePath();
        String rel = path.startsWith(base) ? path.substring(base.length()) : file.getName();
        rel = rel.replace('\\', '/');
        while (rel.startsWith("/")) {
            rel = rel.substring(1);
        }
        return rel.isEmpty() ? file.getName() : rel;
    }
}
