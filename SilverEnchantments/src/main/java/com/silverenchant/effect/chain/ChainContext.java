package com.silverenchant.effect.chain;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;

/**
 * 当前线程正在执行的链路。
 *
 * <p>两个职责：
 * <ol>
 *   <li>{@link #current()}：效果执行期间能拿到当前节点，延迟任务可以用
 *       {@link #run(ExecutionChain, Runnable)} 把链路带进后续 tick，避免绕过保护。</li>
 *   <li>{@link #derived()}：附魔自己造成的伤害/闪电在同步调用期间压入的标记，
 *       事件监听器据此判断「这是衍生事件」并继承父链，而不是当成新的一次独立触发。</li>
 * </ol>
 *
 * <p>所有设置都必须在作用域结束时还原；作用域用 try-with-resources 或 try/finally 保证，
 * 异常路径同样会清理，避免线程池里的线程残留旧链。
 */
public final class ChainContext {

    private static final ThreadLocal<ExecutionChain> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Deque<ExecutionChain>> DERIVED = new ThreadLocal<>();

    private ChainContext() {
    }

    /** 当前线程正在执行的链路，可能为 {@code null}。 */
    @Nullable
    public static ExecutionChain current() {
        return CURRENT.get();
    }

    /**
     * 在指定链路下执行一段逻辑，结束后恢复之前的链路。
     */
    public static void run(@Nullable ExecutionChain chain, @NotNull Runnable action) {
        call(chain, () -> {
            action.run();
            return null;
        });
    }

    /**
     * 同 {@link #run(ExecutionChain, Runnable)}，但可带回一个返回值。
     */
    public static <T> T call(@Nullable ExecutionChain chain, @NotNull Supplier<T> action) {
        if (chain == null) {
            return action.get();
        }
        ExecutionChain previous = CURRENT.get();
        CURRENT.set(chain);
        try {
            return action.get();
        } finally {
            restoreCurrent(previous);
        }
    }

    /**
     * 打开一个「衍生事件」作用域：作用域内同步抛出的伤害/死亡事件都会被视为该链的子事件。
     */
    @NotNull
    public static Scope derivedScope(@Nullable ExecutionChain child) {
        if (child == null) {
            return Scope.NOOP;
        }
        Deque<ExecutionChain> stack = DERIVED.get();
        if (stack == null) {
            stack = new ArrayDeque<>(4);
            DERIVED.set(stack);
        }
        stack.push(child);
        return new Scope(child);
    }

    /** 当前线程所处的衍生链，非衍生事件返回 {@code null}。 */
    @Nullable
    public static ExecutionChain derived() {
        Deque<ExecutionChain> stack = DERIVED.get();
        return stack == null || stack.isEmpty() ? null : stack.peek();
    }

    private static void restoreCurrent(@Nullable ExecutionChain previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    /**
     * 衍生作用域。关闭时必须摘掉自己压入的那一层，嵌套情况下不能误删外层。
     */
    public static final class Scope implements AutoCloseable {

        static final Scope NOOP = new Scope(null);

        @Nullable
        private final ExecutionChain pushed;
        private boolean closed;

        private Scope(@Nullable ExecutionChain pushed) {
            this.pushed = pushed;
        }

        @Override
        public void close() {
            if (closed || pushed == null) {
                return;
            }
            closed = true;
            Deque<ExecutionChain> stack = DERIVED.get();
            if (stack == null) {
                return;
            }
            if (stack.peek() == pushed) {
                stack.pop();
            } else {
                // 嵌套/顺序被打乱时按值移除，绝不无条件 pop 别人的层
                stack.removeFirstOccurrence(pushed);
            }
            if (stack.isEmpty()) {
                DERIVED.remove();
            }
        }
    }
}
