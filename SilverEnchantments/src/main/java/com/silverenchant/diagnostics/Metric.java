package com.silverenchant.diagnostics;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * 单个统计项：调用次数、累计耗时、异常次数、单次峰值。
 *
 * <p>计数器全部是 {@link LongAdder}，多个线程同时命中同一个效果时不会互相阻塞；
 * 峰值用 CAS，允许偶发低估（用于定位"哪次特别慢"，不用于计费）。
 */
final class Metric {

    private final LongAdder calls = new LongAdder();
    private final LongAdder nanos = new LongAdder();
    private final LongAdder errors = new LongAdder();
    private final AtomicLong maxNanos = new AtomicLong();

    /** 只计次数（触发器、条件拦下这类没有独立耗时意义的项）。 */
    void count() {
        calls.increment();
    }

    /**
     * @param elapsed 耗时（纳秒），调用方应保证非负
     * @param failed  本次是否抛异常
     */
    void record(long elapsed, boolean failed) {
        if (elapsed < 0) {
            elapsed = 0;
        }
        calls.increment();
        nanos.add(elapsed);
        if (failed) {
            errors.increment();
        }
        long previous = maxNanos.get();
        if (elapsed > previous) {
            maxNanos.compareAndSet(previous, elapsed);
        }
    }

    long calls() {
        return calls.sum();
    }

    long nanos() {
        return nanos.sum();
    }

    long errors() {
        return errors.sum();
    }

    long maxNanos() {
        return maxNanos.get();
    }

    boolean empty() {
        return calls.sum() == 0L;
    }
}
