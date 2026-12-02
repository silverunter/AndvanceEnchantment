package com.silverenchant.diagnostics;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 可控随机源：所有玩法随机（概率条件、战利品、附魔台、村民、表达式 {@code random}）
 * 都从这里取数，便于用固定种子复现问题。
 *
 * <p>种子为 0 时走 {@link ThreadLocalRandom}（无锁、每个线程独立）；
 * 种子非 0 时使用一把共享的 {@link java.util.Random} 并加锁，保证同一线程的事件流
 * 在相同种子下产生完全相同的序列。
 *
 * <p>注意：固定种子下多线程并发时，取数顺序取决于线程调度，
 * 因此"可复现"只在单线程 / 单人测试服场景成立，报告里需要注明。
 */
public final class RandomSource {

    private static final java.util.Random SHARED = new java.util.Random();

    private static volatile long seed;

    private RandomSource() {
    }

    /**
     * @param value 0 表示恢复系统随机源
     */
    public static void seed(long value) {
        synchronized (SHARED) {
            SHARED.setSeed(value == 0L ? System.nanoTime() : value);
            seed = value;
        }
    }

    public static long seed() {
        return seed;
    }

    public static boolean seeded() {
        return seed != 0L;
    }

    public static double nextDouble() {
        if (seed == 0L) {
            return ThreadLocalRandom.current().nextDouble();
        }
        synchronized (SHARED) {
            return SHARED.nextDouble();
        }
    }

    /**
     * @param bound 上界（不含），必须 &gt; 0
     */
    public static int nextInt(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("bound 必须大于 0: " + bound);
        }
        if (seed == 0L) {
            return ThreadLocalRandom.current().nextInt(bound);
        }
        synchronized (SHARED) {
            return SHARED.nextInt(bound);
        }
    }

    /**
     * @param origin 下界（含）
     * @param bound  上界（含）
     * @return 闭区间内的整数；origin &gt; bound 时返回 origin
     */
    public static int nextInt(int origin, int bound) {
        if (origin >= bound) {
            return origin;
        }
        return origin + nextInt(bound - origin + 1);
    }

    public static long nextLong() {
        if (seed == 0L) {
            return ThreadLocalRandom.current().nextLong();
        }
        synchronized (SHARED) {
            return SHARED.nextLong();
        }
    }
}
