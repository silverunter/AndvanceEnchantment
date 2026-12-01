package com.silverenchant.validation;

/**
 * 配置问题的严重级别。
 *
 * <p>{@link #ERROR} 会让整次加载被拒绝（旧快照继续生效），
 * {@link #WARNING} 只提示，不影响加载。</p>
 */
public enum Severity {

    ERROR("错误"),
    WARNING("警告");

    private final String label;

    Severity(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
