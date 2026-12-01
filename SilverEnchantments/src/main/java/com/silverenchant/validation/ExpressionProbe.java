package com.silverenchant.validation;

/**
 * 判断一个参数值是否「打算写成数值/表达式」。
 *
 * <p>配置里同一个参数既可能是 {@code "0.2 * %level%"}，也可能是 {@code "crit"} 这种纯文本枚举，
 * 校验时不能把后者当表达式报错。规则刻意保守：只有明确带表达式特征的值才做编译与求值。</p>
 */
public final class ExpressionProbe {

    private ExpressionProbe() {
    }

    public static boolean looksNumeric(Object value) {
        if (value instanceof Number) {
            return true;
        }
        if (!(value instanceof String text)) {
            return false;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return true;
        }
        if (trimmed.indexOf('%') >= 0 || trimmed.indexOf('(') >= 0) {
            return true;
        }
        char first = trimmed.charAt(0);
        return Character.isDigit(first) || first == '-' || first == '+' || first == '.';
    }
}
