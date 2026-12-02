import com.silverenchant.enchant.EnchantDefinition;
import com.silverenchant.enchant.EnchantManager;
import com.silverenchant.enchant.LoadResult;
import com.silverenchant.enchant.Rarity;
import com.silverenchant.state.Scope;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * R1 离线回归测试：配置校验 + 原子重载。
 *
 * 不依赖 Paper 服务端（不触碰 Tag / ItemStack / 事件），只验证解析、校验与快照替换。
 * 运行：.test/run-tests.sh
 */
public final class LoadTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<>();

    private static final Logger LOGGER = Logger.getLogger("LoadTest");
    private static Map<String, Rarity> rarities;
    private static Rarity fallback;

    public static void main(String[] args) throws Exception {
        LOGGER.setLevel(java.util.logging.Level.OFF);
        for (java.util.logging.Handler handler : Logger.getLogger("").getHandlers()) {
            handler.setLevel(java.util.logging.Level.OFF);
        }

        rarities = new LinkedHashMap<>();
        rarities.put("common", new Rarity("common", "普通", "<gray>", 100, 1));
        rarities.put("uncommon", new Rarity("uncommon", "优秀", "<green>", 60, 2));
        rarities.put("rare", new Rarity("rare", "稀有", "<aqua>", 30, 3));
        rarities.put("epic", new Rarity("epic", "史诗", "<light_purple>", 12, 4));
        rarities.put("legendary", new Rarity("legendary", "传说", "<gold>", 4, 5));
        fallback = rarities.get("common");

        validConfigLoads();
        duplicateIdRejected();
        unknownEffectRejected();
        unknownTriggerRejected();
        unknownConditionRejected();
        placeholderCycleRejected();
        nonFiniteExpressionRejected();
        unknownTargetRejected();
        unknownArgumentOnlyWarns();
        brokenYamlRejected();
        acquisitionRangeRejected();
        expressionSyntaxErrorRejected();
        unknownPlaceholderInArgumentRejected();
        wrongBooleanArgumentRejected();
        maxLevelTypeRejected();
        unknownConflictOnlyWarns();
        aliasResolves();
        aliasCollisionRejected();
        emptyDirectoryAccepted();
        atomicRetention();
        schemaCoverage();
        shippedConfigsPass();
        emptyArgumentRejected();
        loadOrderPreserved();
        stateAndCooldownParsed();
        negativeCooldownRejected();
        nonNumericCooldownRejected();
        invalidScopeRejected();
        targetArgsParsed();
        legacyTargetStillAccepted();
        invalidSelectorRejected();
        invalidFactionRejected();
        invalidSortRejected();
        unknownEntityTypeRejected();
        targetRadiusOutOfRange();
        targetLimitOutOfRange();
        targetOnNonTargetableEffectWarns();

        System.out.println();
        System.out.println("=====================================");
        System.out.println("passed: " + passed + "   failed: " + failures.size());
        if (!failures.isEmpty()) {
            for (String failure : failures) {
                System.out.println("  FAIL: " + failure);
            }
            System.out.println("=====================================");
            System.exit(1);
        }
        System.out.println("ALL GREEN");
        System.out.println("=====================================");
    }

    // ------------------------------------------------------------------
    // 用例
    // ------------------------------------------------------------------

    private static void validConfigLoads() throws IOException {
        EnchantManager manager = managerFor(Map.of("light.yml", """
                id: light
                display-name: "<red>光"
                max-level: 3
                rarity: common
                targets: [DIAMOND_SWORD]
                placeholder:
                  chance: "10 * %level%"
                effects:
                  - id: damage_add
                    triggers: [melee_attack]
                    amount: "%chance% / 100"
                    conditions:
                      - id: chance
                        chance: "0.5"
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("合法配置被接受", result.accepted());
        check("合法配置加载 1 个附魔", manager.size() == 1);
        check("合法配置没有错误", result.errorCount() == 0);
        check("合法配置无多余警告（实际 " + result.warningCount() + "）", result.warningCount() == 0);
        EnchantDefinition definition = manager.get("light");
        check("附魔可取且等级上限正确", definition != null && definition.maxLevel() == 3);
        check("表达式变量可用 %level%", definition != null && close(definition.placeholderValue("chance", 3), 30));
    }

    private static void duplicateIdRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of(
                "a.yml", minimal("dup", "[DIAMOND_SWORD]"),
                "b.yml", minimal("dup", "[DIAMOND_SWORD]")));
        LoadResult result = manager.load(rarities, fallback);
        check("重复 ID 被拒绝", !result.accepted());
        check("重复 ID 有定位信息", contains(result, "重复"));
        check("重复 ID 时快照为空", manager.size() == 0);
    }

    private static void unknownEffectRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_addd
                    triggers: [melee_attack]
                    amount: 1
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("未知效果被拒绝", !result.accepted());
        check("未知效果定位到 effects[0].id", contains(result, "effects[0].id"));
    }

    private static void unknownTriggerRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_add
                    triggers: [attak]
                    amount: 1
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("未知触发器被拒绝", !result.accepted());
        check("未知触发器有提示", contains(result, "未知触发器"));
    }

    private static void unknownConditionRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_add
                    amount: 1
                    conditions:
                      - id: change
                        chance: 0.5
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("未知条件被拒绝", !result.accepted());
        check("未知条件定位到 conditions[0].id", contains(result, "conditions[0].id"));
    }

    private static void placeholderCycleRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                placeholder:
                  left: "%right% + 1"
                  right: "%left% + 1"
                effects:
                  - id: damage_add
                    amount: "%left%"
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("循环引用被拒绝", !result.accepted());
        check("循环引用有说明", contains(result, "循环"));
    }

    private static void nonFiniteExpressionRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                placeholder:
                  bad: "sqrt(0 - %level%)"
                effects:
                  - id: damage_add
                    amount: "%bad%"
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("NaN 结果被拒绝", !result.accepted());
        check("NaN 有说明", contains(result, "有限数值"));
    }

    private static void unknownTargetRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", minimal("a", "[SOWRD]")));
        LoadResult result = manager.load(rarities, fallback);
        check("未知目标被拒绝", !result.accepted());
        check("未知目标有定位", contains(result, "targets"));
    }

    private static void unknownArgumentOnlyWarns() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_add
                    amount: 1
                    ammount: 5
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("未知参数不阻断加载", result.accepted());
        check("未知参数给警告", contains(result, "未知参数"));
        check("未知参数提示正确键名", contains(result, "amount"));
    }

    private static void brokenYamlRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", "id: a\ntargets: [DIAMOND_SWORD\n"));
        LoadResult result = manager.load(rarities, fallback);
        check("YAML 语法错误被拒绝", !result.accepted());
        check("YAML 错误有说明", contains(result, "YAML"));
    }

    private static void acquisitionRangeRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                max-level: 3
                targets: [DIAMOND_SWORD]
                acquisition:
                  loot:
                    enabled: true
                    min-level: 3
                    max-level: 1
                effects:
                  - id: damage_add
                    amount: 1
                """));
        check("渠道等级区间非法被拒绝", !manager.load(rarities, fallback).accepted());
    }

    private static void expressionSyntaxErrorRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_add
                    amount: "1 + "
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("表达式语法错误被拒绝", !result.accepted());
        check("表达式错误定位到参数", contains(result, "effects[0].amount"));
    }

    private static void unknownPlaceholderInArgumentRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_add
                    amount: "%nope%"
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("未知占位符被拒绝", !result.accepted());
        check("未知占位符有说明", contains(result, "nope"));
    }

    private static void wrongBooleanArgumentRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: lightning
                    effect-only: maybe
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("布尔参数类型错误被拒绝", !result.accepted());
        check("布尔参数错误定位", contains(result, "effect-only"));
    }

    private static void maxLevelTypeRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                max-level: three
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_add
                    amount: 1
                """));
        check("max-level 类型错误被拒绝", !manager.load(rarities, fallback).accepted());
    }

    private static void unknownConflictOnlyWarns() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                conflicts: [nonexistent, sharpness]
                effects:
                  - id: damage_add
                    amount: 1
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("不存在的 conflicts 只警告", result.accepted());
        check("conflicts 警告指出具体 ID", contains(result, "nonexistent"));
    }

    private static void aliasResolves() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                aliases: [legacy_a]
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_add
                    amount: 1
                """));
        manager.load(rarities, fallback);
        check("别名可解析到附魔", manager.get("legacy_a") != null);
        check("别名归一为规范 ID", "a".equals(manager.canonicalId("legacy_a")));
    }

    private static void aliasCollisionRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of(
                "a.yml", """
                        id: a
                        aliases: [b]
                        targets: [DIAMOND_SWORD]
                        effects:
                          - id: damage_add
                            amount: 1
                        """,
                "b.yml", minimal("b", "[DIAMOND_SWORD]")));
        LoadResult result = manager.load(rarities, fallback);
        check("别名与真实 ID 冲突被拒绝", !result.accepted());
        check("别名冲突有说明", contains(result, "冲突"));
    }

    private static void emptyDirectoryAccepted() throws IOException {
        EnchantManager manager = managerFor(Map.of());
        LoadResult result = manager.load(rarities, fallback);
        check("空目录可用（只警告）", result.accepted() && manager.size() == 0);
    }

    private static void atomicRetention() throws IOException {
        Path dir = tempDir();
        File file = write(dir, "light.yml", minimal("light", "[DIAMOND_SWORD]"));
        EnchantManager manager = new EnchantManager(LOGGER, dir.toFile(), name -> {
        });
        manager.load(rarities, fallback);
        EnchantDefinition before = manager.get("light");
        check("初次加载成功", before != null);

        write(dir, "light.yml", """
                id: light
                targets: [DIAMOND_SWORD]
                effects:
                  - id: does_not_exist
                    amount: 1
                """);
        LoadResult rejected = manager.load(rarities, fallback);
        check("非法改动被拒绝", !rejected.accepted());
        check("旧快照仍然生效", manager.get("light") == before);
        check("旧快照数量不变", manager.size() == 1);

        write(dir, "light.yml", minimal("light", "[DIAMOND_SWORD]").replace("damage_add", "damage_multiplier"));
        LoadResult ok = manager.load(rarities, fallback);
        check("修好后可以再次加载", ok.accepted());
        check("新快照替换成功", manager.get("light") != before);
        check("文件确实被写回", file.exists());
    }

    /** 每个已注册的效果 / 条件都必须在参数签名表里登记，否则参数校验会漏掉它们。 */
    private static void schemaCoverage() {
        java.util.List<String> missingEffects = new ArrayList<>();
        for (String id : com.silverenchant.effect.EffectRegistry.ids()) {
            if (!com.silverenchant.validation.ArgSchemas.knowsEffect(id)) {
                missingEffects.add(id);
            }
        }
        java.util.List<String> missingConditions = new ArrayList<>();
        for (String id : com.silverenchant.condition.ConditionRegistry.ids()) {
            if (!com.silverenchant.validation.ArgSchemas.knowsCondition(id)) {
                missingConditions.add(id);
            }
        }
        check("所有效果都有参数签名: " + missingEffects, missingEffects.isEmpty());
        check("所有条件都有参数签名: " + missingConditions, missingConditions.isEmpty());
    }

    /**
     * jar 内随包发布的 9 个默认附魔必须能通过校验。
     *
     * <p>targets 里的类别（SWORD / HELMET …）依赖服务端注册表，离线环境下解析不了，
     * 所以这里把它们替换成具体材质，其余字段（效果、条件、占位符、参数）照原样校验。</p>
     */
    private static void shippedConfigsPass() throws IOException {
        Path source = Path.of("SilverEnchantments/src/main/resources/enchants");
        if (!Files.isDirectory(source)) {
            check("能找到随包附魔目录", false);
            return;
        }
        Path dir = tempDir();
        List<String> names = new ArrayList<>();
        try (var stream = Files.list(source)) {
            for (Path file : stream.filter(p -> p.toString().endsWith(".yml")).toList()) {
                String content = Files.readString(file, StandardCharsets.UTF_8)
                        .replaceAll("(?m)^targets:.*$", "targets: [DIAMOND_SWORD]");
                write(dir, file.getFileName().toString(), content);
                names.add(file.getFileName().toString());
            }
        }

        EnchantManager manager = new EnchantManager(LOGGER, dir.toFile(), name -> {
        });
        LoadResult result = manager.load(rarities, fallback);
        check("随包 " + names.size() + " 个附魔全部通过校验（错误 " + result.errorCount() + "）", result.accepted());
        check("随包附魔全部加载", manager.size() == names.size());
        for (String line : result.report().lines(50)) {
            System.out.println("       随包配置提示: " + line);
        }
    }

    /** 参数写了键却没写值，不能变成 NPE，要报成可定位的错误。 */
    private static void emptyArgumentRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_add
                    amount:
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("空参数值被拒绝", !result.accepted());
        check("空参数值有定位", contains(result, "effects[0].amount"));
    }

    /** GUI 按加载顺序展示附魔，快照不能把顺序打乱。 */
    private static void loadOrderPreserved() throws IOException {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("c.yml", minimal("c", "[DIAMOND_SWORD]"));
        files.put("a.yml", minimal("a", "[DIAMOND_SWORD]"));
        files.put("b.yml", minimal("b", "[DIAMOND_SWORD]"));
        EnchantManager manager = managerFor(files);
        manager.load(rarities, fallback);
        List<String> order = new ArrayList<>();
        for (EnchantDefinition definition : manager.all()) {
            order.add(definition.id());
        }
        check("加载顺序按文件名稳定: " + order, order.equals(List.of("a", "b", "c")));
    }

    // ------------------------------------------------------------------
    // R4：状态与冷却
    // ------------------------------------------------------------------

    private static void stateAndCooldownParsed() throws IOException {
        EnchantManager manager = managerFor(Map.of("combo.yml", """
                id: combo
                max-level: 3
                targets: [DIAMOND_SWORD]
                effects:
                  - id: state_add
                    triggers: [melee_attack]
                    key: stack
                    scope: pair
                    amount: 1
                    max: "3 + %level%"
                    duration: 4
                    cooldown: "1.5 - 0.25 * %level%"
                    cooldown-scope: pair
                  - id: state_clear
                    triggers: [take_damage]
                    key: stack
                    scope: pair
                conditions:
                  - id: state
                    key: stack
                    scope: pair
                    min: 2
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("状态与冷却配置被接受", result.accepted());
        check("状态配置没有警告（实际 " + result.warningCount() + "）", result.warningCount() == 0);
        EnchantDefinition definition = manager.get("combo");
        check("附魔加载成功", definition != null);
        if (definition == null || definition.effects().size() != 2) {
            check("状态效果数量为 2", false);
            return;
        }
        check("状态效果数量为 2", true);
        check("cooldown 被识别", definition.effects().get(0).hasCooldown());
        check("cooldown 表达式原样保留",
                "1.5 - 0.25 * %level%".equals(definition.effects().get(0).cooldown()));
        check("cooldown-scope 解析为 pair", definition.effects().get(0).cooldownScope() == Scope.PAIR);
        check("未写 cooldown 时没有冷却", !definition.effects().get(1).hasCooldown());
        check("冷却作用域默认 player", definition.effects().get(1).cooldownScope() == Scope.PLAYER);
        check("冷却表达式可按等级求值",
                close(definition.evaluate(definition.effects().get(0).cooldown(), 2), 1.0));
    }

    private static void negativeCooldownRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_add
                    triggers: [melee_attack]
                    amount: 1
                    cooldown: -2
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("负冷却被拒绝", !result.accepted());
        check("负冷却定位到 cooldown", contains(result, "cooldown"));
    }

    private static void nonNumericCooldownRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_add
                    triggers: [melee_attack]
                    amount: 1
                    cooldown: soon
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("非数值冷却被拒绝", !result.accepted());
        check("非数值冷却给出表达式提示", contains(result, "秒数或数值表达式"));
    }

    private static void invalidScopeRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: state_add
                    triggers: [melee_attack]
                    key: stack
                    scope: everyone
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("未知作用域被拒绝", !result.accepted());
        check("未知作用域列出可选值", contains(result, "player / item / target / pair"));
    }

    // ------------------------------------------------------------------
    // R6：目标选择
    // ------------------------------------------------------------------

    private static void targetArgsParsed() throws IOException {
        EnchantManager manager = managerFor(Map.of("sniper.yml", """
                id: sniper
                max-level: 3
                targets: [BOW]
                effects:
                  - id: damage
                    triggers: [projectile_hit]
                    amount: "2 * %level%"
                    target: radius
                    radius: 5
                    limit: 3
                    types: [ZOMBIE, SKELETON]
                    faction: enemy
                    line-of-sight: true
                    sort: health
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("目标选择配置被接受", result.accepted());
        check("目标选择配置没有警告（实际 " + result.warningCount() + "）", result.warningCount() == 0);
        check("damage 效果随附魔一起加载", manager.get("sniper") != null);
    }

    private static void legacyTargetStillAccepted() throws IOException {
        EnchantManager manager = managerFor(Map.of("legacy.yml", """
                id: legacy
                targets: [DIAMOND_SWORD]
                effects:
                  - id: ignite
                    triggers: [melee_attack]
                    target: self
                    ticks: 40
                  - id: potion_effect
                    triggers: [melee_attack]
                    effect: slowness
                    target: victim
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("旧写法 target: self / victim 仍然接受", result.accepted());
        check("旧写法没有警告（实际 " + result.warningCount() + "）", result.warningCount() == 0);
    }

    private static void invalidSelectorRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: ignite
                    triggers: [melee_attack]
                    target: everyone
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("未知目标选择被拒绝", !result.accepted());
        check("未知目标选择列出可选值", contains(result, "目标只能是"));
    }

    private static void invalidFactionRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: ignite
                    triggers: [melee_attack]
                    target: radius
                    faction: neutral
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("未知阵营被拒绝", !result.accepted());
        check("未知阵营列出可选值", contains(result, "阵营只能是"));
    }

    private static void invalidSortRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: ignite
                    triggers: [melee_attack]
                    target: radius
                    sort: random
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("未知排序被拒绝", !result.accepted());
        check("未知排序列出可选值", contains(result, "排序只能是"));
    }

    private static void unknownEntityTypeRejected() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: ignite
                    triggers: [melee_attack]
                    target: radius
                    types: [ZOMBIE, NOT_A_MOB]
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("不存在的实体类型被拒绝", !result.accepted());
        check("实体类型错误带名字", contains(result, "NOT_A_MOB"));
    }

    private static void targetRadiusOutOfRange() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: ignite
                    triggers: [melee_attack]
                    target: radius
                    radius: 99
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("超范围半径被拒绝", !result.accepted());
        check("半径错误说明取值范围", contains(result, "半径必须在"));
    }

    private static void targetLimitOutOfRange() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: ignite
                    triggers: [melee_attack]
                    target: radius
                    limit: 200
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("超范围数量上限被拒绝", !result.accepted());
        check("数量上限错误说明取值范围", contains(result, "数量上限必须在"));
    }

    private static void targetOnNonTargetableEffectWarns() throws IOException {
        EnchantManager manager = managerFor(Map.of("a.yml", """
                id: a
                targets: [DIAMOND_SWORD]
                effects:
                  - id: damage_add
                    triggers: [melee_attack]
                    amount: 1
                    target: self
                """));
        LoadResult result = manager.load(rarities, fallback);
        check("改数值的效果不认 target（仍然加载）", result.accepted());
        check("改数值的效果写 target 会告警", result.warningCount() >= 1);
        check("告警说明是未知参数", contains(result, "未知参数"));
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------
    private static EnchantManager managerFor(Map<String, String> files) throws IOException {
        Path dir = tempDir();
        for (Map.Entry<String, String> entry : files.entrySet()) {
            write(dir, entry.getKey(), entry.getValue());
        }
        return new EnchantManager(LOGGER, dir.toFile(), name -> {
        });
    }

    private static Path tempDir() throws IOException {
        Path dir = Files.createTempDirectory("se-loadtest");
        return dir;
    }

    private static File write(Path dir, String name, String content) {
        try {
            Path file = dir.resolve(name);
            Files.createDirectories(file.getParent());
            Files.writeString(file, content, StandardCharsets.UTF_8);
            return file.toFile();
        } catch (IOException exception) {
            throw new RuntimeException(exception);
        }
    }

    private static String minimal(String id, String targets) {
        return """
                id: %s
                targets: %s
                effects:
                  - id: damage_add
                    triggers: [melee_attack]
                    amount: 1
                """.formatted(id, targets);
    }

    private static boolean close(double a, double b) {
        return Math.abs(a - b) < 1.0E-6;
    }

    private static boolean contains(LoadResult result, String needle) {
        for (String line : result.report().lines(200)) {
            if (line.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("  ok   " + name);
        } else {
            failures.add(name);
            System.out.println("  FAIL " + name);
        }
    }
}
