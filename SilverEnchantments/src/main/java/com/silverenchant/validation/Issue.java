package com.silverenchant.validation;

/**
 * 一条配置问题，带足够定位信息：文件、配置键、说明。
 *
 * @param severity 级别
 * @param file     相对 enchants/ 的文件路径，例如 {@code combat/lightning.yml}
 * @param key      配置键路径，例如 {@code effects[0].damage}，可为 null
 * @param message  说明
 */
public record Issue(Severity severity, String file, String key, String message) {

    public static Issue error(String file, String key, String message) {
        return new Issue(Severity.ERROR, file, key, message);
    }

    public static Issue warning(String file, String key, String message) {
        return new Issue(Severity.WARNING, file, key, message);
    }

    public boolean isError() {
        return severity == Severity.ERROR;
    }

    /**
     * 单行控制台输出：{@code [错误] light.yml @ effects[0].id -> 未知效果: ligthning}
     */
    public String format() {
        StringBuilder builder = new StringBuilder();
        builder.append('[').append(severity.label()).append("] ");
        builder.append(file == null || file.isBlank() ? "<unknown>" : file);
        if (key != null && !key.isBlank()) {
            builder.append(" @ ").append(key);
        }
        builder.append(" -> ").append(message);
        return builder.toString();
    }
}
