package com.silverenchant.expression;

import com.silverenchant.diagnostics.RandomSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 轻量数学表达式。
 *
 * <p>支持 {@code + - * / % ^}、括号、函数（min/max/abs/floor/ceil/round/sqrt/pow/clamp/random）
 * 以及 {@code %level%} 形式的占位符。表达式会被编译成节点树并缓存，适合在战斗事件中反复求值。</p>
 */
public final class Expression {

    @FunctionalInterface
    private interface Node {
        double eval(Map<String, Double> variables);
    }

    private final Node root;

    private Expression(Node root) {
        this.root = root;
    }

    public static Expression compile(String source) {
        if (source == null || source.isBlank()) {
            throw new ExpressionException("表达式不能为空");
        }
        Parser parser = new Parser(source);
        Node node = parser.parseExpression();
        parser.expectEnd();
        return new Expression(node);
    }

    public double evaluate(Map<String, Double> variables) {
        return root.eval(variables);
    }

    // ------------------------------------------------------------------
    // 词法
    // ------------------------------------------------------------------

    private enum Kind { NUMBER, PLACEHOLDER, IDENTIFIER, OPERATOR, END }

    private record Token(Kind kind, String text, double number) {
    }

    private static List<Token> tokenize(String source) {
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);

            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }

            if (Character.isDigit(c) || (c == '.' && i + 1 < source.length() && Character.isDigit(source.charAt(i + 1)))) {
                int start = i;
                boolean dot = false;
                while (i < source.length()) {
                    char current = source.charAt(i);
                    if (Character.isDigit(current)) {
                        i++;
                    } else if (current == '.' && !dot) {
                        dot = true;
                        i++;
                    } else {
                        break;
                    }
                }
                String text = source.substring(start, i);
                try {
                    tokens.add(new Token(Kind.NUMBER, text, Double.parseDouble(text)));
                } catch (NumberFormatException exception) {
                    throw new ExpressionException("无效的数字: " + text, exception);
                }
                continue;
            }

            if (c == '%') {
                int close = source.indexOf('%', i + 1);
                if (close > i + 1) {
                    String name = source.substring(i + 1, close);
                    if (isValidName(name)) {
                        tokens.add(new Token(Kind.PLACEHOLDER, name, 0));
                        i = close + 1;
                        continue;
                    }
                }
                tokens.add(new Token(Kind.OPERATOR, "%", 0));
                i++;
                continue;
            }

            if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < source.length()
                        && (Character.isLetterOrDigit(source.charAt(i)) || source.charAt(i) == '_')) {
                    i++;
                }
                tokens.add(new Token(Kind.IDENTIFIER, source.substring(start, i).toLowerCase(Locale.ROOT), 0));
                continue;
            }

            if ("+-*/^(),".indexOf(c) >= 0) {
                tokens.add(new Token(Kind.OPERATOR, String.valueOf(c), 0));
                i++;
                continue;
            }

            throw new ExpressionException("表达式包含无法识别的字符: '" + c + "'");
        }
        tokens.add(new Token(Kind.END, "", 0));
        return tokens;
    }

    private static boolean isValidName(String name) {
        if (name.isEmpty() || name.length() > 48) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_') {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------
    // 语法
    // ------------------------------------------------------------------

    private static final class Parser {

        private final List<Token> tokens;
        private int position;

        private Parser(String source) {
            this.tokens = tokenize(source);
        }

        private Node parseExpression() {
            Node left = parseTerm();
            while (true) {
                Token token = peek();
                if (isOperator(token, "+")) {
                    next();
                    Node right = parseTerm();
                    Node lhs = left;
                    left = variables -> lhs.eval(variables) + right.eval(variables);
                } else if (isOperator(token, "-")) {
                    next();
                    Node right = parseTerm();
                    Node lhs = left;
                    left = variables -> lhs.eval(variables) - right.eval(variables);
                } else {
                    return left;
                }
            }
        }

        private Node parseTerm() {
            Node left = parseUnary();
            while (true) {
                Token token = peek();
                if (isOperator(token, "*")) {
                    next();
                    Node right = parseUnary();
                    Node lhs = left;
                    left = variables -> lhs.eval(variables) * right.eval(variables);
                } else if (isOperator(token, "/")) {
                    next();
                    Node right = parseUnary();
                    Node lhs = left;
                    left = variables -> lhs.eval(variables) / right.eval(variables);
                } else if (isOperator(token, "%")) {
                    next();
                    Node right = parseUnary();
                    Node lhs = left;
                    left = variables -> lhs.eval(variables) % right.eval(variables);
                } else {
                    return left;
                }
            }
        }

        private Node parseUnary() {
            Token token = peek();
            if (isOperator(token, "-")) {
                next();
                Node value = parseUnary();
                return variables -> -value.eval(variables);
            }
            if (isOperator(token, "+")) {
                next();
                return parseUnary();
            }
            return parsePower();
        }

        private Node parsePower() {
            Node base = parsePrimary();
            if (isOperator(peek(), "^")) {
                next();
                Node exponent = parseUnary();
                return variables -> Math.pow(base.eval(variables), exponent.eval(variables));
            }
            return base;
        }

        private Node parsePrimary() {
            Token token = next();

            if (token.kind() == Kind.NUMBER) {
                double value = token.number();
                return variables -> value;
            }

            if (token.kind() == Kind.PLACEHOLDER) {
                String name = token.text();
                return variables -> {
                    Double value = variables.get(name);
                    if (value == null) {
                        throw new ExpressionException("未知占位符: %" + name + "%");
                    }
                    return value;
                };
            }

            if (token.kind() == Kind.IDENTIFIER) {
                String name = token.text();
                if (!isOperator(peek(), "(")) {
                    return switch (name) {
                        case "pi" -> variables -> Math.PI;
                        case "e" -> variables -> Math.E;
                        case "random" -> variables -> RandomSource.nextDouble();
                        default -> throw new ExpressionException("未知标识符: " + name);
                    };
                }
                next();
                List<Node> arguments = new ArrayList<>();
                if (!isOperator(peek(), ")")) {
                    arguments.add(parseExpression());
                    while (isOperator(peek(), ",")) {
                        next();
                        arguments.add(parseExpression());
                    }
                }
                if (!isOperator(peek(), ")")) {
                    throw new ExpressionException("函数 " + name + " 缺少右括号");
                }
                next();
                return buildFunction(name, arguments);
            }

            if (token.kind() == Kind.OPERATOR && "(".equals(token.text())) {
                Node inner = parseExpression();
                if (!isOperator(peek(), ")")) {
                    throw new ExpressionException("缺少右括号");
                }
                next();
                return inner;
            }

            throw new ExpressionException("表达式语法错误，位置: " + token.text());
        }

        private Node buildFunction(String name, List<Node> arguments) {
            return switch (name) {
                case "min" -> {
                    requireAtLeastOne(name, arguments);
                    yield variables -> {
                        double result = arguments.get(0).eval(variables);
                        for (int index = 1; index < arguments.size(); index++) {
                            result = Math.min(result, arguments.get(index).eval(variables));
                        }
                        return result;
                    };
                }
                case "max" -> {
                    requireAtLeastOne(name, arguments);
                    yield variables -> {
                        double result = arguments.get(0).eval(variables);
                        for (int index = 1; index < arguments.size(); index++) {
                            result = Math.max(result, arguments.get(index).eval(variables));
                        }
                        return result;
                    };
                }
                case "abs" -> single(name, arguments, Math::abs);
                case "floor" -> single(name, arguments, Math::floor);
                case "ceil" -> single(name, arguments, Math::ceil);
                case "round" -> single(name, arguments, value -> Math.round(value));
                case "sqrt" -> single(name, arguments, Math::sqrt);
                case "pow" -> {
                    requireArgs(name, arguments, 2);
                    Node base = arguments.get(0);
                    Node exponent = arguments.get(1);
                    yield variables -> Math.pow(base.eval(variables), exponent.eval(variables));
                }
                case "clamp" -> {
                    requireArgs(name, arguments, 3);
                    Node value = arguments.get(0);
                    Node min = arguments.get(1);
                    Node max = arguments.get(2);
                    yield variables -> Math.min(max.eval(variables), Math.max(min.eval(variables), value.eval(variables)));
                }
                default -> throw new ExpressionException("未知函数: " + name);
            };
        }

        private Node single(String name, List<Node> arguments, java.util.function.DoubleUnaryOperator operator) {
            requireArgs(name, arguments, 1);
            Node argument = arguments.get(0);
            return variables -> operator.applyAsDouble(argument.eval(variables));
        }

        private void requireArgs(String name, List<Node> arguments, int expected) {
            if (arguments.size() != expected) {
                throw new ExpressionException("函数 " + name + " 需要 " + expected + " 个参数，实际为 " + arguments.size());
            }
        }

        private void requireAtLeastOne(String name, List<Node> arguments) {
            if (arguments.isEmpty()) {
                throw new ExpressionException(name + " 至少需要一个参数");
            }
        }

        private Token peek() {
            return tokens.get(position);
        }

        private Token next() {
            return tokens.get(position++);
        }

        private boolean isOperator(Token token, String operator) {
            return token.kind() == Kind.OPERATOR && token.text().equals(operator);
        }

        private void expectEnd() {
            if (peek().kind() != Kind.END) {
                throw new ExpressionException("表达式末尾存在多余内容: " + peek().text());
            }
        }
    }
}
