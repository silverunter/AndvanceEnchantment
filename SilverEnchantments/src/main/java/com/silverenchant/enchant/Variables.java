package com.silverenchant.enchant;

import com.silverenchant.diagnostics.RandomSource;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * 只读变量表：{@code level} / {@code max_level} / 预解析占位符 / 惰性 {@code random}。
 *
 * <p>一次求值只新建这一个视图对象（约 32 字节），不再重建 HashMap，也不在 {@code get} 里装箱：
 * 等级相关的值都由 {@link EnchantDefinition} 按等级预先装箱好，这里只是转发一次哈希查找。</p>
 *
 * <p>{@code random} 采用惰性取样：表达式没有引用它时不会消耗随机数，
 * 同一表达式内多次引用得到同一个值——与旧实现的可见行为一致。</p>
 */
final class Variables extends AbstractMap<String, Double> {

    private final Map<String, Double> values;
    private Double random;

    Variables(Map<String, Double> values) {
        this.values = values;
    }

    @Override
    public Double get(Object key) {
        if (key instanceof String name && name.equals("random")) {
            return sample();
        }
        return values.get(key);
    }

    @Override
    public boolean containsKey(Object key) {
        return get(key) != null;
    }

    @Override
    public Set<Entry<String, Double>> entrySet() {
        return Collections.emptySet();
    }

    private Double sample() {
        Double value = random;
        if (value == null) {
            value = RandomSource.nextDouble();
            random = value;
        }
        return value;
    }
}
