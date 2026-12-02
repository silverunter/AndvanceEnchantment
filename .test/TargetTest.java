import com.silverenchant.targeting.Faction;
import com.silverenchant.targeting.TargetCandidate;
import com.silverenchant.targeting.TargetKind;
import com.silverenchant.targeting.TargetOrder;
import com.silverenchant.targeting.TargetPicker;
import com.silverenchant.targeting.TargetSpec;
import com.silverenchant.targeting.TargetTypes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * R6 离线回归：目标选择器。
 *
 * 只覆盖不依赖 Bukkit 实体的部分：枚举解析、配置归一化（半径/数量/类型名）、
 * 过滤、排序稳定性、数量截断与空目标。Bukkit 侧的 TargetResolver 需要真实世界，
 * 只能实机验证，这里不假装测过。
 *
 * 运行：.test/run-tests.sh
 */
public final class TargetTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<>();

    public static void main(String[] args) {
        kindParsing();
        factionParsing();
        orderParsing();
        specDefaults();
        specClamps();
        typesNormalized();
        pickerSortsByDistance();
        pickerTieBreaksById();
        pickerSelfRule();
        pickerDropsDeadAndSpectator();
        pickerFiltersTypes();
        pickerFiltersFaction();
        pickerFiltersSight();
        pickerRadiusBoundary();
        pickerLimit();
        pickerUnlimitedCapped();
        pickerEmpty();
        pickerStableAcrossShuffle();
        orderVariants();
        nearestFastPathMatchesBruteForce();
        describeText();
        entityTypeLookup();
        benchmark();

        System.out.println();
        System.out.println("=====================================");
        System.out.println("passed: " + passed + "   failed: " + failures.size());
        if (!failures.isEmpty()) {
            for (String failure : failures) {
                System.out.println("  FAILED: " + failure);
            }
            System.out.println("=====================================");
            System.exit(1);
        }
        System.out.println("R6 目标选择：全部通过");
        System.out.println("=====================================");
    }

    // ------------------------------------------------------------------
    // 枚举解析
    // ------------------------------------------------------------------

    private static void kindParsing() {
        check("self", TargetKind.parse("self") == TargetKind.SELF);
        check("SELF 大小写不敏感", TargetKind.parse("  SeLf ") == TargetKind.SELF);
        check("me 是 self 别名", TargetKind.parse("me") == TargetKind.SELF);
        check("target 是 victim 别名", TargetKind.parse("target") == TargetKind.VICTIM);
        check("victim", TargetKind.parse("victim") == TargetKind.VICTIM);
        check("attacker", TargetKind.parse("attacker") == TargetKind.ATTACKER);
        check("damager 是 attacker 别名", TargetKind.parse("damager") == TargetKind.ATTACKER);
        check("nearest", TargetKind.parse("nearest") == TargetKind.NEAREST);
        check("all 是 radius 别名", TargetKind.parse("all") == TargetKind.RADIUS);
        check("未知选择返回 null", TargetKind.parse("everyone") == null);
        check("空字符串返回 null", TargetKind.parse("") == null);
        check("null 返回 null", TargetKind.parse(null) == null);

        check("self 不是空间选择", !TargetKind.SELF.spatial());
        check("victim 不是空间选择", !TargetKind.VICTIM.spatial());
        check("attacker 不是空间选择", !TargetKind.ATTACKER.spatial());
        check("nearest 是空间选择", TargetKind.NEAREST.spatial());
        check("radius 是空间选择", TargetKind.RADIUS.spatial());
        check("names 覆盖 5 种", TargetKind.names().size() == 5);
    }

    private static void factionParsing() {
        check("any", Faction.parse("any") == Faction.ANY);
        check("team 是 ally 别名", Faction.parse("team") == Faction.ALLY);
        check("enemies 是 enemy 别名", Faction.parse("enemies") == Faction.ENEMY);
        check("未知阵营返回 null", Faction.parse("neutral") == null);
        check("names 覆盖 3 种", Faction.names().size() == 3);
    }

    private static void orderParsing() {
        check("nearest", TargetOrder.parse("nearest") == TargetOrder.NEAREST);
        check("closest 是 nearest 别名", TargetOrder.parse("closest") == TargetOrder.NEAREST);
        check("hp 是 health 别名", TargetOrder.parse("hp") == TargetOrder.HEALTH);
        check("hp-desc", TargetOrder.parse("hp-desc") == TargetOrder.HEALTH_DESC);
        check("未知排序返回 null", TargetOrder.parse("random") == null);
        check("names 覆盖 4 种", TargetOrder.names().size() == 4);
    }

    // ------------------------------------------------------------------
    // 配置归一化
    // ------------------------------------------------------------------

    private static void specDefaults() {
        TargetSpec victim = TargetSpec.victim();
        check("默认目标是 victim", victim.kind() == TargetKind.VICTIM);
        check("victim 默认不退化为自己", !victim.selfFallback());
        check("victim 默认不空间扫描", !victim.spatial());
        check("victim 默认 limit 1", victim.limit() == 1);

        check("self 默认目标是 self", TargetSpec.self().kind() == TargetKind.SELF);

        TargetSpec potion = TargetSpec.victimOrSelf();
        check("potion 默认保留 selfFallback", potion.selfFallback());
        check("withSelfFallback 可关闭", !potion.withSelfFallback(false).selfFallback());
        check("withSelfFallback 不改其他字段",
                potion.withSelfFallback(false).kind() == potion.kind()
                        && potion.withSelfFallback(false).limit() == potion.limit());

        TargetSpec area = TargetSpec.area(6, 4);
        check("area 是 radius 选择", area.kind() == TargetKind.RADIUS);
        check("area 半径生效", close(area.radius(), 6));
        check("area 数量生效", area.limit() == 4);
        check("area 默认不移除自己滤镜（include-self=false）", !area.includeSelf());

        check("默认类型集为空（不过滤）", victim.types().isEmpty());
        check("默认阵营 any", victim.faction() == Faction.ANY);
        check("默认排序 nearest", victim.order() == TargetOrder.NEAREST);
    }

    private static void specClamps() {
        TargetSpec tiny = TargetSpec.area(-3, 1);
        check("负半径夹到下限 " + TargetSpec.MIN_RADIUS, close(tiny.radius(), TargetSpec.MIN_RADIUS));

        TargetSpec huge = TargetSpec.area(512, 1);
        check("超大半径夹到上限 " + TargetSpec.MAX_RADIUS, close(huge.radius(), TargetSpec.MAX_RADIUS));

        TargetSpec nan = new TargetSpec(TargetKind.RADIUS, Double.NaN, 1, Set.of(), Faction.ANY,
                false, false, TargetOrder.NEAREST, false);
        check("NaN 半径退回 4.0", close(nan.radius(), 4.0));

        check("limit 0 表示不限", TargetSpec.area(4, 0).limit() == 0);
        check("负 limit 归一为不限", TargetSpec.area(4, -9).limit() == 0);
        check("limit 夹到 " + TargetSpec.MAX_LIMIT,
                TargetSpec.area(4, 999).limit() == TargetSpec.MAX_LIMIT);

        TargetSpec nullKind = new TargetSpec(null, 4, 1, null, null, false, false, null, false);
        check("null kind 归一为 victim", nullKind.kind() == TargetKind.VICTIM);
        check("null faction 归一为 any", nullKind.faction() == Faction.ANY);
        check("null order 归一为 nearest", nullKind.order() == TargetOrder.NEAREST);
        check("null types 归一为空集", nullKind.types().isEmpty());
    }

    private static void typesNormalized() {
        Set<String> types = TargetSpec.types(List.of("zombie", " minecraft:Skeleton ", "ZOMBIE", "", "  "));
        check("大小写归一", types.contains("ZOMBIE"));
        check("命名空间前缀被去掉", types.contains("SKELETON"));
        check("重复项合并（" + types.size() + " 项）", types.size() == 2);
        check("空串被丢弃", !types.contains(""));

        check("空格转下划线", "IRON_GOLEM".equals(TargetTypes.normalize("iron golem")));
        check("命名空间归一", "ZOMBIE".equals(TargetTypes.normalize("minecraft:ZOMBIE")));
        check("null 归一为空串", "".equals(TargetTypes.normalize(null)));

        check("ZOMBIE 是合法实体类型", TargetTypes.isKnown("zombie"));
        check("写错的实体类型被识别", !TargetTypes.isKnown("NOT_A_MOB"));
        check("空名不是合法类型", !TargetTypes.isKnown("  "));
    }

    // ------------------------------------------------------------------
    // 过滤与排序
    // ------------------------------------------------------------------

    private static void pickerSortsByDistance() {
        List<TargetCandidate> pool = List.of(
                TargetCandidate.of(1, "ZOMBIE", 3.0),
                TargetCandidate.of(2, "SKELETON", 0.5),
                TargetCandidate.of(3, "CREEPER", 1.5));
        List<TargetCandidate> picked = TargetPicker.select(pool, TargetSpec.area(4, 0));
        check("按距离由近到远", ids(picked).equals(List.of(2L, 3L, 1L)));
    }

    private static void pickerTieBreaksById() {
        List<TargetCandidate> pool = List.of(
                TargetCandidate.of(9, "ZOMBIE", 2.0),
                TargetCandidate.of(4, "ZOMBIE", 2.0),
                TargetCandidate.of(7, "ZOMBIE", 2.0));
        List<TargetCandidate> picked = TargetPicker.select(pool, TargetSpec.area(4, 0));
        check("同距离按实体 ID 升序", ids(picked).equals(List.of(4L, 7L, 9L)));
    }

    private static void pickerSelfRule() {
        TargetCandidate self = new TargetCandidate(1, "PLAYER", 0.0, 20, false, true, true, false, true);
        TargetCandidate other = TargetCandidate.of(2, "ZOMBIE", 1.0);
        List<TargetCandidate> pool = List.of(self, other);

        check("默认排除自己", ids(TargetPicker.select(pool, TargetSpec.area(4, 0))).equals(List.of(2L)));

        TargetSpec withSelf = new TargetSpec(TargetKind.RADIUS, 4, 0, Set.of(), Faction.ANY,
                false, true, TargetOrder.NEAREST, false);
        check("include-self 后包含自己",
                ids(TargetPicker.select(pool, withSelf)).equals(List.of(1L, 2L)));
    }

    private static void pickerDropsDeadAndSpectator() {
        TargetCandidate dead = new TargetCandidate(1, "ZOMBIE", 1.0, 0, false, false, false, false, true);
        TargetCandidate spectator = new TargetCandidate(2, "PLAYER", 1.0, 20, false, false, true, true, true);
        TargetCandidate alive = TargetCandidate.of(3, "ZOMBIE", 2.0);
        List<TargetCandidate> picked = TargetPicker.select(List.of(dead, spectator, alive),
                TargetSpec.area(4, 0));
        check("死亡目标被丢弃", ids(picked).equals(List.of(3L)));
    }

    private static void pickerFiltersTypes() {
        List<TargetCandidate> pool = List.of(
                TargetCandidate.of(1, "ZOMBIE", 1.0),
                TargetCandidate.of(2, "PLAYER", 1.5),
                TargetCandidate.of(3, "SKELETON", 2.0));
        TargetSpec spec = new TargetSpec(TargetKind.RADIUS, 4, 0, Set.of("PLAYER"), Faction.ANY,
                false, false, TargetOrder.NEAREST, false);
        check("只保留白名单类型", ids(TargetPicker.select(pool, spec)).equals(List.of(2L)));

        TargetSpec empty = TargetSpec.area(4, 0);
        check("空白名单等于不过滤", TargetPicker.select(pool, empty).size() == 3);
    }

    private static void pickerFiltersFaction() {
        TargetCandidate ally = new TargetCandidate(1, "PLAYER", 1.0, 20, true, false, true, false, true);
        TargetCandidate enemy = TargetCandidate.of(2, "ZOMBIE", 1.0);
        List<TargetCandidate> pool = List.of(ally, enemy);

        TargetSpec allyOnly = new TargetSpec(TargetKind.RADIUS, 4, 0, Set.of(), Faction.ALLY,
                false, false, TargetOrder.NEAREST, false);
        check("ally 只留队友", ids(TargetPicker.select(pool, allyOnly)).equals(List.of(1L)));

        TargetSpec enemyOnly = new TargetSpec(TargetKind.RADIUS, 4, 0, Set.of(), Faction.ENEMY,
                false, false, TargetOrder.NEAREST, false);
        check("enemy 只留敌人", ids(TargetPicker.select(pool, enemyOnly)).equals(List.of(2L)));
    }

    private static void pickerFiltersSight() {
        TargetCandidate hidden = new TargetCandidate(1, "ZOMBIE", 1.0, 20, false, false, true, false, false);
        TargetCandidate visible = TargetCandidate.of(2, "ZOMBIE", 2.0);
        List<TargetCandidate> pool = List.of(hidden, visible);

        check("默认不看视线", TargetPicker.select(pool, TargetSpec.area(4, 0)).size() == 2);

        TargetSpec los = new TargetSpec(TargetKind.RADIUS, 4, 0, Set.of(), Faction.ANY,
                true, false, TargetOrder.NEAREST, false);
        check("line-of-sight 只留可见目标", ids(TargetPicker.select(pool, los)).equals(List.of(2L)));
    }

    private static void pickerRadiusBoundary() {
        List<TargetCandidate> pool = List.of(
                TargetCandidate.of(1, "ZOMBIE", 3.0),
                TargetCandidate.of(2, "ZOMBIE", 3.05));
        List<TargetCandidate> picked = TargetPicker.select(pool, TargetSpec.area(3.0, 0));
        check("圆心半径上的目标保留，超出 0.05 的丢弃", ids(picked).equals(List.of(1L)));
    }

    private static void pickerLimit() {
        List<TargetCandidate> pool = new ArrayList<>();
        for (int index = 0; index < 10; index++) {
            pool.add(TargetCandidate.of(index, "ZOMBIE", 10 - index));
        }
        List<TargetCandidate> picked = TargetPicker.select(pool, TargetSpec.area(16, 3));
        check("limit 截断到 3 个", picked.size() == 3);
        check("截断的是最近的 3 个", ids(picked).equals(List.of(9L, 8L, 7L)));

        List<TargetCandidate> nearest = TargetPicker.select(pool, TargetSpec.single(TargetKind.NEAREST));
        check("nearest 默认只取 1 个", nearest.size() == 1);
        check("nearest 取最近的那个", nearest.get(0).id() == 9);
    }

    private static void pickerUnlimitedCapped() {
        List<TargetCandidate> pool = new ArrayList<>();
        for (int index = 0; index < TargetSpec.MAX_POOL + 40; index++) {
            pool.add(TargetCandidate.of(index, "ZOMBIE", 1.0 + index * 0.001));
        }
        List<TargetCandidate> picked = TargetPicker.select(pool, TargetSpec.area(16, 0));
        check("不限数量时仍受 " + TargetSpec.MAX_POOL + " 硬上限约束",
                picked.size() == TargetSpec.MAX_POOL);
    }

    private static void pickerEmpty() {
        check("空池返回空", TargetPicker.select(List.of(), TargetSpec.area(4, 0)).isEmpty());
        check("null 池返回空", TargetPicker.select(null, TargetSpec.area(4, 0)).isEmpty());

        List<TargetCandidate> allDead = List.of(
                new TargetCandidate(1, "ZOMBIE", 1.0, 0, false, false, false, false, true));
        check("全部不合格返回空", TargetPicker.select(allDead, TargetSpec.area(4, 0)).isEmpty());
    }

    private static void pickerStableAcrossShuffle() {
        List<TargetCandidate> pool = new ArrayList<>();
        Random random = new Random(20261202L);
        for (int index = 0; index < 64; index++) {
            pool.add(new TargetCandidate(index, index % 2 == 0 ? "ZOMBIE" : "SKELETON",
                    random.nextInt(8) * 0.5, 5 + random.nextInt(15),
                    index % 7 == 0, false, true, false, true));
        }
        TargetSpec spec = TargetSpec.area(8, 6);
        List<Long> first = ids(TargetPicker.select(pool, spec));
        boolean stable = true;
        for (int attempt = 0; attempt < 20; attempt++) {
            List<TargetCandidate> shuffled = new ArrayList<>(pool);
            Collections.shuffle(shuffled, random);
            if (!ids(TargetPicker.select(shuffled, spec)).equals(first)) {
                stable = false;
                break;
            }
        }
        check("打乱输入顺序结果一致（排序稳定）", stable);
        check("结果为 6 个", first.size() == 6);
    }

    private static void orderVariants() {
        List<TargetCandidate> pool = List.of(
                new TargetCandidate(1, "ZOMBIE", 1.0, 18, false, false, true, false, true),
                new TargetCandidate(2, "ZOMBIE", 3.0, 4, false, false, true, false, true),
                new TargetCandidate(3, "ZOMBIE", 2.0, 9, false, false, true, false, true));

        TargetSpec farthest = new TargetSpec(TargetKind.RADIUS, 8, 0, Set.of(), Faction.ANY,
                false, false, TargetOrder.FARTHEST, false);
        check("farthest 由远到近", ids(TargetPicker.select(pool, farthest)).equals(List.of(2L, 3L, 1L)));

        TargetSpec health = new TargetSpec(TargetKind.RADIUS, 8, 0, Set.of(), Faction.ANY,
                false, false, TargetOrder.HEALTH, false);
        check("health 血量由低到高", ids(TargetPicker.select(pool, health)).equals(List.of(2L, 3L, 1L)));

        TargetSpec healthDesc = new TargetSpec(TargetKind.RADIUS, 8, 0, Set.of(), Faction.ANY,
                false, false, TargetOrder.HEALTH_DESC, false);
        check("health-desc 血量由高到低", ids(TargetPicker.select(pool, healthDesc)).equals(List.of(1L, 3L, 2L)));
    }

    /** nearest 的结果必须等于「过滤后取 (距离, ID) 最小」的暴力解。 */
    private static void nearestFastPathMatchesBruteForce() {
        Random random = new Random(77L);
        boolean same = true;
        String detail = "";
        for (int round = 0; round < 200; round++) {
            List<TargetCandidate> pool = new ArrayList<>();
            int size = 1 + random.nextInt(40);
            for (int index = 0; index < size; index++) {
                pool.add(new TargetCandidate(index, "ZOMBIE", random.nextInt(30) * 0.5,
                        20, false, index == 3, random.nextInt(5) != 0, false, true));
            }
            TargetSpec spec = TargetSpec.single(TargetKind.NEAREST);
            List<TargetCandidate> picked = TargetPicker.select(pool, spec);
            TargetCandidate best = null;
            for (TargetCandidate candidate : pool) {
                if (!candidate.alive() || candidate.self() || candidate.distance() > spec.radius()) {
                    continue;
                }
                if (best == null || candidate.distance() < best.distance()
                        || (candidate.distance() == best.distance() && candidate.id() < best.id())) {
                    best = candidate;
                }
            }
            List<Long> expected = best == null ? List.of() : List.of(best.id());
            if (!ids(picked).equals(expected)) {
                same = false;
                detail = "第 " + round + " 轮：期望 " + expected + "，实际 " + ids(picked);
                break;
            }
        }
        check("nearest 与暴力最小一致" + (same ? "" : "（" + detail + "）"), same);
    }

    private static void describeText() {
        check("victim 描述只有类型", "victim".equals(TargetSpec.victim().describe()));
        String area = TargetSpec.area(6, 3).describe();
        check("radius 描述含半径（" + area + "）", area.startsWith("radius") && area.contains("r=6.0"));
        check("radius 描述含数量", area.contains("limit=3"));
        check("radius 描述含排序", area.contains("order=nearest"));

        TargetSpec full = new TargetSpec(TargetKind.RADIUS, 5, 2, Set.of("ZOMBIE"), Faction.ENEMY,
                true, true, TargetOrder.HEALTH, false);
        String text = full.describe();
        check("完整描述含类型", text.contains("types=ZOMBIE"));
        check("完整描述含阵营", text.contains("faction=enemy"));
        check("完整描述含视线", text.contains("los"));
        check("完整描述含 self", text.contains("self"));
    }

    private static void entityTypeLookup() {
        // 每次调用都走缓存，这里确认重复查询结果一致（也顺便压一下缓存命中）
        boolean consistent = true;
        for (int index = 0; index < 1000; index++) {
            if (!TargetTypes.isKnown("ZOMBIE") || TargetTypes.isKnown("NOT_A_MOB")) {
                consistent = false;
                break;
            }
        }
        check("类型查询结果稳定", consistent);
    }

    private static void benchmark() {
        List<TargetCandidate> pool = new ArrayList<>();
        for (int index = 0; index < 64; index++) {
            pool.add(new TargetCandidate(index, "ZOMBIE", index * 0.1, 20, false, false, true, false, true));
        }
        List<TargetCandidate> small = pool.subList(0, 8);
        TargetSpec area = TargetSpec.area(8, 4);
        TargetSpec nearest = TargetSpec.single(TargetKind.NEAREST);

        bench("筛选 64 候选 → 4 目标", () -> TargetPicker.select(pool, area));
        bench("筛选 8 候选 → 4 目标", () -> TargetPicker.select(small, area));
        bench("筛选 8 候选 → 最近 1 个", () -> TargetPicker.select(small, nearest));
        bench("构造默认配置（radius/limit）", () -> TargetSpec.area(8, 4));
    }

    private static void bench(String label, Runnable action) {
        final int rounds = 200_000;
        for (int index = 0; index < 20_000; index++) {
            action.run();
        }
        long start = System.nanoTime();
        for (int index = 0; index < rounds; index++) {
            action.run();
        }
        long elapsed = System.nanoTime() - start;
        System.out.printf("  %s：%.1f ns/次%n", label, elapsed / (double) rounds);
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private static List<Long> ids(List<TargetCandidate> candidates) {
        List<Long> ids = new ArrayList<>(candidates.size());
        for (TargetCandidate candidate : candidates) {
            ids.add(candidate.id());
        }
        return ids;
    }

    private static boolean close(double a, double b) {
        return Math.abs(a - b) < 1.0e-9;
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
        } else {
            failures.add(name);
            System.out.println("  FAIL " + name);
        }
    }
}
