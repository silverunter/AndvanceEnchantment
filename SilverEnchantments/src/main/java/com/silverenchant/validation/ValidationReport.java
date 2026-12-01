package com.silverenchant.validation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一次加载/校验产生的全部问题。
 *
 * <p>只要包含任意 {@link Severity#ERROR}，本次加载就会被整体拒绝，
 * 运行中的旧快照保持不变。</p>
 */
public final class ValidationReport {

    private static final ValidationReport EMPTY = new ValidationReport(List.of());

    private final List<Issue> issues;
    private final int errors;
    private final int warnings;

    public ValidationReport(List<Issue> issues) {
        this.issues = List.copyOf(issues);
        int errorCount = 0;
        int warningCount = 0;
        for (Issue issue : this.issues) {
            if (issue.isError()) {
                errorCount++;
            } else {
                warningCount++;
            }
        }
        this.errors = errorCount;
        this.warnings = warningCount;
    }

    public static ValidationReport empty() {
        return EMPTY;
    }

    public List<Issue> issues() {
        return issues;
    }

    public boolean hasErrors() {
        return errors > 0;
    }

    public int errorCount() {
        return errors;
    }

    public int warningCount() {
        return warnings;
    }

    public List<Issue> errors() {
        return filter(true);
    }

    public List<Issue> warnings() {
        return filter(false);
    }

    private List<Issue> filter(boolean error) {
        List<Issue> result = new ArrayList<>();
        for (Issue issue : issues) {
            if (issue.isError() == error) {
                result.add(issue);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * 给控制台/聊天栏用的行，最多 {@code limit} 条，超出的部分以省略行收尾。
     */
    public List<String> lines(int limit) {
        List<String> result = new ArrayList<>();
        int count = 0;
        for (Issue issue : issues) {
            if (count++ >= limit) {
                result.add("... 还有 " + (issues.size() - limit) + " 条问题，详见控制台");
                break;
            }
            result.add(issue.format());
        }
        return result;
    }

    public String summary() {
        return errors + " 处错误 / " + warnings + " 处警告";
    }
}
