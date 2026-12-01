package com.silverenchant.enchant;

import com.silverenchant.validation.ValidationReport;

/**
 * 一次加载尝试的结果。
 *
 * <p>{@code snapshot} 永远是「如果是合法配置，本来会生效的那份数据」；
 * 是否提交由调用方根据 {@link #accepted()} 决定。</p>
 */
public record LoadResult(EnchantSnapshot snapshot, ValidationReport report) {

    public boolean accepted() {
        return !report.hasErrors();
    }

    public int errorCount() {
        return report.errorCount();
    }

    public int warningCount() {
        return report.warningCount();
    }
}
