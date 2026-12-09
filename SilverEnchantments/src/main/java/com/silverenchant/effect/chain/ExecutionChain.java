package com.silverenchant.effect.chain;

import com.silverenchant.diagnostics.RandomSource;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 一条触发链上的执行节点。
 *
 * <p>语义：
 * <ul>
 *   <li>{@link #enter(String)}：某个附魔在当前事件上真正开始执行，返回的执行节点会把
 *       {@code 附魔@触发器} 写进祖先路径。路径里已有的节点无法再次进入，A→B→A 因此中断。</li>
 *   <li>{@link #derive(String)}：当前节点派生出新的伤害/闪电等「衍生事件」，深度 +1，
 *       祖先路径继承。深度超限时返回 {@code null}，衍生事件直接被拦下。</li>
 *   <li>预算（{@link Budget}）在同一条链的所有节点间共享，用来兜住「宽链表」——
 *       例如一次爆炸同时命中二十个目标，每个目标又触发护甲附魔。</li>
 * </ul>
 *
 * <p>本类刻意不引用任何 Bukkit 类型，方便脱离服务端做离线测试。
 */
public final class ExecutionChain {

    /** 配置缺失时的深度上限：允许「原始事件 → 一次衍生」，不再继续。 */
    public static final int DEFAULT_MAX_DEPTH = 2;
    /** 配置缺失时的单链效果执行预算。 */
    public static final int DEFAULT_BUDGET = 128;

    private final String id;
    private final int depth;
    private final int maxDepth;
    private final Set<String> path;
    private final Budget budget;
    private final long startedAt;
    private final String origin;

    private ExecutionChain(String id, int depth, int maxDepth, Set<String> path, Budget budget,
                           long startedAt, String origin) {
        this.id = id;
        this.depth = depth;
        this.maxDepth = maxDepth;
        this.path = path;
        this.budget = budget;
        this.startedAt = startedAt;
        this.origin = origin;
    }

    /**
     * 新建一条链。每次原始事件（玩家真正打出的伤害、破坏方块、物品掉耐久等）一条。
     */
    public static ExecutionChain root(int maxDepth, int budget) {
        int depthLimit = Math.max(0, Math.min(16, maxDepth));
        Budget shared = new Budget(Math.max(1, budget));
        return new ExecutionChain(randomId(), 0, depthLimit, Set.of(), shared,
                System.currentTimeMillis(), "root");
    }

    /**
     * 进入某个附魔的执行节点。
     *
     * @param node 形如 {@code life_steal@melee_attack} 的节点标识
     * @return 执行该附魔时应使用的新节点；若该节点已在祖先路径中（成环）则返回 {@code null}
     */
    public ExecutionChain enter(String node) {
        if (node == null || node.isBlank()) {
            return this;
        }
        if (path.contains(node)) {
            return null;
        }
        Set<String> next = new LinkedHashSet<>(path);
        next.add(node);
        return new ExecutionChain(id, depth, maxDepth, Collections.unmodifiableSet(next), budget,
                startedAt, node);
    }

    /**
     * 派生一个新的执行节点，用于附魔自己造成的二次伤害/真实闪电。
     *
     * @return 深度仍在允许范围内时返回子节点，否则 {@code null}
     */
    public ExecutionChain derive(String cause) {
        if (!canDerive()) {
            return null;
        }
        return new ExecutionChain(id, depth + 1, maxDepth, path, budget, startedAt, cause);
    }

    /** 是否还允许再派生一层。 */
    public boolean canDerive() {
        return depth < maxDepth;
    }

    /** 消耗一次效果执行预算。 */
    public boolean consume() {
        return budget.take();
    }

    /** Claim an event-local action across every node sharing this chain's budget. */
    public boolean claimOnce(Object event, String key) {
        return event != null && key != null && budget.claimOnce(event, key);
    }

    /** 剩余预算（仅用于日志）。 */
    public int remainingBudget() {
        return budget.remaining();
    }

    /** 链是否已经过期（延迟任务复活旧链时用）。 */
    public boolean expired(long ttlMillis) {
        return ttlMillis > 0 && System.currentTimeMillis() - startedAt > ttlMillis;
    }

    public String id() {
        return id;
    }

    /** 已经派生了几层：0 = 原始事件，1 = 附魔造成的衍生事件。 */
    public int depth() {
        return depth;
    }

    public int maxDepth() {
        return maxDepth;
    }

    public String origin() {
        return origin;
    }

    /** 祖先路径快照，仅用于日志与测试。 */
    public Set<String> path() {
        return path;
    }

    /** 形如 {@code 3f2a91d0#1} 的短标识，直接放进日志。 */
    public String fingerprint() {
        return id + "#" + depth;
    }

    public String describe() {
        return fingerprint() + (origin.equals("root") ? "" : " (" + origin + ")")
                + " path=" + path + " budget=" + budget.remaining();
    }

    @Override
    public String toString() {
        return "ExecutionChain[" + describe() + "]";
    }

    /**
     * 8 位十六进制短 ID。手写补零而不是 {@code String.format}：
     * 每条链都要生成一次，格式化器在热路径上明显偏贵。
     */
    private static String randomId() {
        String hex = Integer.toHexString((int) RandomSource.nextLong());
        if (hex.length() >= 8) {
            return hex;
        }
        StringBuilder builder = new StringBuilder(8);
        for (int index = hex.length(); index < 8; index++) {
            builder.append('0');
        }
        return builder.append(hex).toString();
    }

    /**
     * 链内共享的预算计数器，允许跨线程（延迟任务）扣减。
     */
    private static final class Budget {

        private final AtomicInteger remaining;
        private final java.util.Map<Object, Set<String>> claims = new java.util.WeakHashMap<>();

        private Budget(int initial) {
            this.remaining = new AtomicInteger(initial);
        }

        boolean take() {
            while (true) {
                int current = remaining.get();
                if (current <= 0) {
                    return false;
                }
                if (remaining.compareAndSet(current, current - 1)) {
                    return true;
                }
            }
        }

        int remaining() {
            return remaining.get();
        }

        synchronized boolean claimOnce(Object event, String key) {
            return claims.computeIfAbsent(event, ignored -> new java.util.HashSet<>()).add(key);
        }
    }
}
