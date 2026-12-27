package com.javablocks.core.script;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * JB Script: a small, pure-Java, GDScript-inspired indentation language for gameplay prototyping.
 *
 * <p>Supported: variables, arithmetic/comparison/boolean operators, strings, lists, if/elif/else,
 * while, for-in, break/continue, re-usable functions with recursion, print/output capture and host
 * bridge calls. Execution is bounded by a step budget to keep runaway scripts from freezing a game.
 * GraalVM/JS embedding is intentionally left as an optional extension point.</p>
 */
public final class JbScript {
    private static final int MAX_RANGE_RESULTS = 100_000;

    private final Interpreter interpreter;

    public JbScript() {
        this(null);
    }

    public JbScript(ScriptHost host) {
        this.interpreter = new Interpreter(host);
        registerBuiltins(interpreter);
    }

    @FunctionalInterface
    public interface ScriptHost {
        Object invoke(String function, List<Object> args);
    }

    @FunctionalInterface
    public interface ScriptCallable {
        Object call(List<Object> args);
    }

    /** Error raised by lexing, parsing or evaluation. */
    public static final class ScriptException extends RuntimeException {
        public ScriptException(String message) {
            super(message);
        }
    }

    /** Registers a host/native function callable from scripts as {@code name(args...)}. */
    public void registerNative(String name, ScriptCallable callable) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("native name required");
        if (callable == null) throw new IllegalArgumentException("callable required");
        interpreter.natives.put(name, callable);
    }

    /** Lexes, parses and runs a program in the global environment. Returns the top-level return value or null. */
    public Object execute(String source) {
        List<Token> tokens = lex(source == null ? "" : source);
        Program program = new Parser(tokens).parseProgram();
        return interpreter.run(program);
    }

    /** Invokes a previously defined script function (or native) from Java. */
    public Object call(String function, Object... args) {
        return interpreter.invoke(function, args == null ? List.of() : Arrays.asList(args));
    }

    public void setGlobal(String name, Object value) {
        interpreter.globals.define(name, value);
    }

    public Object getGlobal(String name) {
        return interpreter.globals.get(name);
    }

    public List<Object> output() {
        return List.copyOf(interpreter.output);
    }

    public void clearOutput() {
        interpreter.output.clear();
    }

    public void setMaxSteps(long maxSteps) {
        if (maxSteps < 1) throw new IllegalArgumentException("maxSteps must be >= 1");
        interpreter.maxSteps = maxSteps;
    }

    // ------------------------------------------------------------------------------------------------
    // Lexer
    // ------------------------------------------------------------------------------------------------

    private enum TokenType { IDENT, NUMBER, STRING, OP, NEWLINE, INDENT, DEDENT, EOF }

    private record Token(TokenType type, String text, double number, int line) {
        boolean isIdent(String word) {
            return type == TokenType.IDENT && text.equals(word);
        }

        boolean isOp(String op) {
            return type == TokenType.OP && text.equals(op);
        }
    }

    private static ScriptException error(int line, String message) {
        return new ScriptException("Line " + line + ": " + message);
    }

    private static List<Token> lex(String source) {
        String normalized = source.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        List<Token> tokens = new ArrayList<>();
        List<Integer> indents = new ArrayList<>();
        indents.add(0);
        for (int lineIndex = 0; lineIndex < lines.length; lineIndex++) {
            int lineNo = lineIndex + 1;
            String line = lines[lineIndex];
            int indent = 0;
            int i = 0;
            while (i < line.length() && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) {
                indent += line.charAt(i) == '\t' ? 4 : 1;
                i++;
            }
            if (i >= line.length() || line.charAt(i) == '#') continue;
            int current = indents.get(indents.size() - 1);
            if (indent > current) {
                indents.add(indent);
                tokens.add(new Token(TokenType.INDENT, "", 0, lineNo));
            } else if (indent < current) {
                while (indents.size() > 1 && indent < indents.get(indents.size() - 1)) {
                    indents.remove(indents.size() - 1);
                    tokens.add(new Token(TokenType.DEDENT, "", 0, lineNo));
                }
                if (indent != indents.get(indents.size() - 1)) {
                    throw error(lineNo, "Inconsistent indentation");
                }
            }
            while (i < line.length()) {
                char c = line.charAt(i);
                if (c == ' ' || c == '\t') {
                    i++;
                } else if (c == '#') {
                    break;
                } else if (Character.isDigit(c)) {
                    int start = i;
                    while (i < line.length() && Character.isDigit(line.charAt(i))) i++;
                    if (i + 1 < line.length() && line.charAt(i) == '.' && Character.isDigit(line.charAt(i + 1))) {
                        i++;
                        while (i < line.length() && Character.isDigit(line.charAt(i))) i++;
                    }
                    String text = line.substring(start, i);
                    tokens.add(new Token(TokenType.NUMBER, text, Double.parseDouble(text), lineNo));
                } else if (Character.isLetter(c) || c == '_') {
                    int start = i;
                    while (i < line.length() && (Character.isLetterOrDigit(line.charAt(i)) || line.charAt(i) == '_')) i++;
                    tokens.add(new Token(TokenType.IDENT, line.substring(start, i), 0, lineNo));
                } else if (c == '"' || c == '\'') {
                    char quote = c;
                    i++;
                    StringBuilder sb = new StringBuilder();
                    boolean closed = false;
                    while (i < line.length()) {
                        char ch = line.charAt(i++);
                        if (ch == quote) {
                            closed = true;
                            break;
                        }
                        if (ch == '\\') {
                            if (i >= line.length()) throw error(lineNo, "Unterminated escape sequence");
                            char esc = line.charAt(i++);
                            switch (esc) {
                                case 'n' -> sb.append('\n');
                                case 't' -> sb.append('\t');
                                case 'r' -> sb.append('\r');
                                case '\\' -> sb.append('\\');
                                case '"' -> sb.append('"');
                                case '\'' -> sb.append('\'');
                                default -> throw error(lineNo, "Unknown escape: \\" + esc);
                            }
                        } else {
                            sb.append(ch);
                        }
                    }
                    if (!closed) throw error(lineNo, "Unterminated string literal");
                    tokens.add(new Token(TokenType.STRING, sb.toString(), 0, lineNo));
                } else {
                    String two = i + 1 < line.length() ? line.substring(i, i + 2) : "";
                    if (!two.isEmpty() && List.of("==", "!=", "<=", ">=", "+=", "-=", "*=", "/=").contains(two)) {
                        tokens.add(new Token(TokenType.OP, two, 0, lineNo));
                        i += 2;
                    } else if ("+-*/%()[],:=<>".indexOf(c) >= 0) {
                        tokens.add(new Token(TokenType.OP, String.valueOf(c), 0, lineNo));
                        i++;
                    } else {
                        throw error(lineNo, "Unexpected character: " + c);
                    }
                }
            }
            tokens.add(new Token(TokenType.NEWLINE, "", 0, lineNo));
        }
        while (indents.size() > 1) {
            indents.remove(indents.size() - 1);
            tokens.add(new Token(TokenType.DEDENT, "", 0, lines.length));
        }
        tokens.add(new Token(TokenType.EOF, "", 0, lines.length));
        return tokens;
    }

    // ------------------------------------------------------------------------------------------------
    // Parser
    // ------------------------------------------------------------------------------------------------

    private static final class Parser {
        private final List<Token> tokens;
        private int pos;

        Parser(List<Token> tokens) {
            this.tokens = tokens;
        }

        Program parseProgram() {
            List<Stmt> body = new ArrayList<>();
            skipNewlines();
            while (!check(TokenType.EOF)) {
                body.add(parseStatement());
                skipNewlines();
            }
            return new Program(body);
        }

        private Token peek() {
            return tokens.get(pos);
        }

        private Token peek(int offset) {
            return tokens.get(Math.min(tokens.size() - 1, pos + offset));
        }

        private Token advance() {
            return tokens.get(pos++);
        }

        private boolean check(TokenType type) {
            return peek().type == type;
        }

        private boolean checkIdent(String word) {
            return peek().isIdent(word);
        }

        private boolean checkOp(String op) {
            return peek().isOp(op);
        }

        private boolean matchIdent(String word) {
            if (checkIdent(word)) {
                advance();
                return true;
            }
            return false;
        }

        private boolean matchOp(String op) {
            if (checkOp(op)) {
                advance();
                return true;
            }
            return false;
        }

        private void skipNewlines() {
            while (check(TokenType.NEWLINE)) advance();
        }

        private Token expect(TokenType type, String what) {
            if (!check(type)) throw error(peek().line, "Expected " + what + " but found '" + describe(peek()) + "'");
            return advance();
        }

        private Token expectOp(String op) {
            if (!checkOp(op)) throw error(peek().line, "Expected '" + op + "' but found '" + describe(peek()) + "'");
            return advance();
        }

        private String expectIdent() {
            if (!check(TokenType.IDENT)) throw error(peek().line, "Expected identifier but found '" + describe(peek()) + "'");
            return advance().text;
        }

        private static String describe(Token token) {
            return token.type == TokenType.NEWLINE ? "newline" : token.type == TokenType.EOF ? "end of file" : token.text;
        }

        private void expectLineEnd() {
            if (check(TokenType.NEWLINE)) {
                advance();
            } else if (!check(TokenType.EOF) && !check(TokenType.DEDENT)) {
                throw error(peek().line, "Unexpected token '" + describe(peek()) + "' at end of line");
            }
        }

        private Stmt parseStatement() {
            Token start = peek();
            if (matchIdent("if")) return parseIf(start.line);
            if (matchIdent("while")) {
                Expr condition = parseExpression();
                expectOp(":");
                List<Stmt> body = parseBlock();
                return new WhileStmt(start.line, condition, body);
            }
            if (matchIdent("for")) {
                String variable = expectIdent();
                if (!matchIdent("in")) throw error(peek().line, "Expected 'in' in for loop");
                Expr iterable = parseExpression();
                expectOp(":");
                List<Stmt> body = parseBlock();
                return new ForStmt(start.line, variable, iterable, body);
            }
            if (matchIdent("func")) {
                String name = expectIdent();
                expectOp("(");
                List<String> params = new ArrayList<>();
                if (!checkOp(")")) {
                    do {
                        params.add(expectIdent());
                    } while (matchOp(","));
                }
                expectOp(")");
                expectOp(":");
                List<Stmt> body = parseBlock();
                return new FuncDecl(start.line, name, params, body);
            }
            if (matchIdent("return")) {
                Expr value = null;
                if (!check(TokenType.NEWLINE) && !check(TokenType.DEDENT) && !check(TokenType.EOF)) value = parseExpression();
                expectLineEnd();
                return new ReturnStmt(value);
            }
            if (matchIdent("break")) {
                expectLineEnd();
                return new BreakStmt();
            }
            if (matchIdent("continue")) {
                expectLineEnd();
                return new ContinueStmt();
            }
            if (matchIdent("var")) {
                String name = expectIdent();
                Expr initializer = null;
                if (matchOp("=")) initializer = parseExpression();
                expectLineEnd();
                return new VarDecl(name, initializer);
            }
            Expr expr = parseExpression();
            if (checkOp("=") || checkOp("+=") || checkOp("-=") || checkOp("*=") || checkOp("/=")) {
                String op = advance().text;
                Expr value = parseExpression();
                expectLineEnd();
                return new AssignStmt(start.line, expr, op, value);
            }
            expectLineEnd();
            return new ExprStmt(expr);
        }

        private List<Stmt> parseBlock() {
            if (!check(TokenType.NEWLINE)) throw error(peek().line, "Expected newline after ':'");
            advance();
            skipNewlines();
            expect(TokenType.INDENT, "an indented block");
            List<Stmt> body = new ArrayList<>();
            skipNewlines();
            while (!check(TokenType.DEDENT) && !check(TokenType.EOF)) {
                body.add(parseStatement());
                skipNewlines();
            }
            expect(TokenType.DEDENT, "end of indented block");
            if (body.isEmpty()) throw error(peek().line, "Empty block");
            return body;
        }

        private Stmt parseIf(int line) {
            List<IfBranch> branches = new ArrayList<>();
            Expr condition = parseExpression();
            expectOp(":");
            branches.add(new IfBranch(condition, parseBlock()));
            while (checkIdent("elif")) {
                // Indentation/DEDENT structure guarantees elif starts a sibling branch of this if.
                advance();
                Expr elifCondition = parseExpression();
                expectOp(":");
                branches.add(new IfBranch(elifCondition, parseBlock()));
            }
            List<Stmt> elseBody = null;
            if (checkIdent("else")) {
                advance();
                expectOp(":");
                elseBody = parseBlock();
            }
            return new IfStmt(line, branches, elseBody);
        }

        private Expr parseExpression() {
            return parseOr();
        }

        private Expr parseOr() {
            Expr left = parseAnd();
            while (matchIdent("or")) left = new LogicalExpr(left, "or", parseAnd());
            return left;
        }

        private Expr parseAnd() {
            Expr left = parseNot();
            while (matchIdent("and")) left = new LogicalExpr(left, "and", parseNot());
            return left;
        }

        private Expr parseNot() {
            if (matchIdent("not")) return new UnaryExpr("not", parseNot());
            return parseComparison();
        }

        private Expr parseComparison() {
            Expr left = parseAdditive();
            while (checkOp("==") || checkOp("!=") || checkOp("<") || checkOp("<=") || checkOp(">") || checkOp(">=")) {
                String op = advance().text;
                left = new BinaryExpr(left, op, parseAdditive());
            }
            return left;
        }

        private Expr parseAdditive() {
            Expr left = parseMultiplicative();
            while (checkOp("+") || checkOp("-")) {
                String op = advance().text;
                left = new BinaryExpr(left, op, parseMultiplicative());
            }
            return left;
        }

        private Expr parseMultiplicative() {
            Expr left = parseUnary();
            while (checkOp("*") || checkOp("/") || checkOp("%")) {
                String op = advance().text;
                left = new BinaryExpr(left, op, parseUnary());
            }
            return left;
        }

        private Expr parseUnary() {
            if (matchOp("-")) return new UnaryExpr("-", parseUnary());
            return parsePostfix();
        }

        private Expr parsePostfix() {
            Expr expr = parsePrimary();
            while (true) {
                if (matchOp("(")) {
                    List<Expr> args = new ArrayList<>();
                    if (!checkOp(")")) {
                        do {
                            args.add(parseExpression());
                        } while (matchOp(","));
                    }
                    expectOp(")");
                    expr = new CallExpr(expr, args);
                } else if (matchOp("[")) {
                    Expr index = parseExpression();
                    expectOp("]");
                    expr = new IndexExpr(expr, index);
                } else {
                    break;
                }
            }
            return expr;
        }

        private Expr parsePrimary() {
            Token token = peek();
            if (token.type == TokenType.NUMBER) {
                advance();
                return new LiteralExpr(token.number);
            }
            if (token.type == TokenType.STRING) {
                advance();
                return new LiteralExpr(token.text);
            }
            if (token.type == TokenType.IDENT) {
                advance();
                return switch (token.text) {
                    case "true" -> new LiteralExpr(Boolean.TRUE);
                    case "false" -> new LiteralExpr(Boolean.FALSE);
                    case "null" -> new LiteralExpr(null);
                    default -> new VarExpr(token.text);
                };
            }
            if (matchOp("(")) {
                Expr inner = parseExpression();
                expectOp(")");
                return inner;
            }
            if (matchOp("[")) {
                List<Expr> elements = new ArrayList<>();
                if (!checkOp("]")) {
                    do {
                        elements.add(parseExpression());
                    } while (matchOp(","));
                }
                expectOp("]");
                return new ListExpr(elements);
            }
            throw error(token.line, "Expected expression but found '" + describe(token) + "'");
        }
    }

    // ------------------------------------------------------------------------------------------------
    // AST
    // ------------------------------------------------------------------------------------------------

    private interface Stmt {
        void exec(Interpreter in);
    }

    private interface Expr {
        Object eval(Interpreter in);

        default void assign(Interpreter in, Object value) {
            throw new ScriptException("Invalid assignment target");
        }
    }

    private record Program(List<Stmt> body) {
    }

    private record ExprStmt(Expr expr) implements Stmt {
        @Override
        public void exec(Interpreter in) {
            in.tick();
            expr.eval(in);
        }
    }

    private record VarDecl(String name, Expr initializer) implements Stmt {
        @Override
        public void exec(Interpreter in) {
            in.tick();
            in.env.define(name, initializer == null ? null : initializer.eval(in));
        }
    }

    private record AssignStmt(int line, Expr target, String op, Expr value) implements Stmt {
        @Override
        public void exec(Interpreter in) {
            in.tick();
            if ("=".equals(op)) {
                target.assign(in, value.eval(in));
                return;
            }
            Object current = target.eval(in);
            Object rhs = value.eval(in);
            String binaryOp = op.substring(0, 1);
            target.assign(in, Interpreter.binary(binaryOp, current, rhs));
        }
    }

    private record IfBranch(Expr condition, List<Stmt> body) {
    }

    private record IfStmt(int line, List<IfBranch> branches, List<Stmt> elseBody) implements Stmt {
        @Override
        public void exec(Interpreter in) {
            in.tick();
            for (IfBranch branch : branches) {
                if (Interpreter.truthy(branch.condition.eval(in))) {
                    in.execBlock(branch.body);
                    return;
                }
            }
            if (elseBody != null) in.execBlock(elseBody);
        }
    }

    private record WhileStmt(int line, Expr condition, List<Stmt> body) implements Stmt {
        @Override
        public void exec(Interpreter in) {
            in.tick();
            while (Interpreter.truthy(condition.eval(in))) {
                in.tick();
                try {
                    in.execBlock(body);
                } catch (BreakSignal ignored) {
                    break;
                } catch (ContinueSignal ignored) {
                    // next iteration
                }
            }
        }
    }

    private record ForStmt(int line, String variable, Expr iterable, List<Stmt> body) implements Stmt {
        @Override
        public void exec(Interpreter in) {
            in.tick();
            Object value = iterable.eval(in);
            if (!(value instanceof List<?> list)) throw new ScriptException("for loop expects a list");
            in.pushScope();
            try {
                for (Object item : list) {
                    in.tick();
                    in.env.define(variable, item);
                    try {
                        for (Stmt stmt : body) stmt.exec(in);
                    } catch (BreakSignal ignored) {
                        break;
                    } catch (ContinueSignal ignored) {
                        // next item
                    }
                }
            } finally {
                in.popScope();
            }
        }
    }

    private record FuncDecl(int line, String name, List<String> params, List<Stmt> body) implements Stmt {
        @Override
        public void exec(Interpreter in) {
            in.tick();
            in.functions.put(name, this);
        }
    }

    private record ReturnStmt(Expr value) implements Stmt {
        @Override
        public void exec(Interpreter in) {
            in.tick();
            throw new ReturnSignal(value == null ? null : value.eval(in));
        }
    }

    private record BreakStmt() implements Stmt {
        @Override
        public void exec(Interpreter in) {
            throw BreakSignal.INSTANCE;
        }
    }

    private record ContinueStmt() implements Stmt {
        @Override
        public void exec(Interpreter in) {
            throw ContinueSignal.INSTANCE;
        }
    }

    private record LiteralExpr(Object value) implements Expr {
        @Override
        public Object eval(Interpreter in) {
            return value;
        }
    }

    private record VarExpr(String name) implements Expr {
        @Override
        public Object eval(Interpreter in) {
            return in.env.get(name);
        }

        @Override
        public void assign(Interpreter in, Object value) {
            in.env.assign(name, value);
        }
    }

    private record ListExpr(List<Expr> elements) implements Expr {
        @Override
        public Object eval(Interpreter in) {
            List<Object> values = new ArrayList<>(elements.size());
            for (Expr element : elements) values.add(element.eval(in));
            return values;
        }
    }

    private record UnaryExpr(String op, Expr operand) implements Expr {
        @Override
        public Object eval(Interpreter in) {
            Object value = operand.eval(in);
            if ("not".equals(op)) return !Interpreter.truthy(value);
            return -Interpreter.number(value, "unary -");
        }
    }

    private record BinaryExpr(Expr left, String op, Expr right) implements Expr {
        @Override
        public Object eval(Interpreter in) {
            return Interpreter.binary(op, left.eval(in), right.eval(in));
        }
    }

    private record LogicalExpr(Expr left, String op, Expr right) implements Expr {
        @Override
        public Object eval(Interpreter in) {
            boolean lhs = Interpreter.truthy(left.eval(in));
            if ("and".equals(op)) return lhs && Interpreter.truthy(right.eval(in));
            return lhs || Interpreter.truthy(right.eval(in));
        }
    }

    private record IndexExpr(Expr target, Expr index) implements Expr {
        @Override
        public Object eval(Interpreter in) {
            Object container = target.eval(in);
            int idx = resolveIndex(in, container);
            if (container instanceof List<?> list) return list.get(idx);
            if (container instanceof String str) return String.valueOf(str.charAt(idx));
            throw new ScriptException("Value is not indexable");
        }

        @SuppressWarnings("unchecked")
        @Override
        public void assign(Interpreter in, Object value) {
            Object container = target.eval(in);
            int idx = resolveIndex(in, container);
            if (container instanceof List<?> list) ((List<Object>) list).set(idx, value);
            else throw new ScriptException("Only lists support index assignment");
        }

        private int resolveIndex(Interpreter in, Object container) {
            int size;
            if (container instanceof List<?> list) size = list.size();
            else if (container instanceof String str) size = str.length();
            else throw new ScriptException("Value is not indexable");
            int resolved = (int) Interpreter.number(index.eval(in), "index");
            if (resolved < 0) resolved += size;
            if (resolved < 0 || resolved >= size) throw new ScriptException("Index " + resolved + " out of bounds for length " + size);
            return resolved;
        }
    }

    private record CallExpr(Expr callee, List<Expr> args) implements Expr {
        @Override
        public Object eval(Interpreter in) {
            if (!(callee instanceof VarExpr)) throw new ScriptException("Only named functions can be called");
            String varName = ((VarExpr) callee).name();
            List<Object> values = new ArrayList<>(args.size());
            for (Expr arg : args) values.add(arg.eval(in));
            return in.invokeInternal(varName, values);
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Interpreter
    // ------------------------------------------------------------------------------------------------

    private static final class Env {
        private final Env parent;
        private final Map<String, Object> values = new LinkedHashMap<>();

        Env(Env parent) {
            this.parent = parent;
        }

        void define(String name, Object value) {
            values.put(name, value);
        }

        Object get(String name) {
            for (Env env = this; env != null; env = env.parent) {
                if (env.values.containsKey(name)) return env.values.get(name);
            }
            throw new ScriptException("Undefined variable: " + name);
        }

        void assign(String name, Object value) {
            for (Env env = this; env != null; env = env.parent) {
                if (env.values.containsKey(name)) {
                    env.values.put(name, value);
                    return;
                }
            }
            throw new ScriptException("Cannot assign to undefined variable: " + name);
        }
    }

    private static final class ReturnSignal extends RuntimeException {
        final Object value;

        ReturnSignal(Object value) {
            super(null, null, false, false);
            this.value = value;
        }
    }

    private static final class BreakSignal extends RuntimeException {
        static final BreakSignal INSTANCE = new BreakSignal();

        private BreakSignal() {
            super(null, null, false, false);
        }
    }

    private static final class ContinueSignal extends RuntimeException {
        static final ContinueSignal INSTANCE = new ContinueSignal();

        private ContinueSignal() {
            super(null, null, false, false);
        }
    }

    private static final class Interpreter {
        final Env globals = new Env(null);
        Env env = globals;
        final Map<String, FuncDecl> functions = new LinkedHashMap<>();
        final Map<String, ScriptCallable> natives = new LinkedHashMap<>();
        final List<Object> output = new ArrayList<>();
        final ScriptHost host;
        long steps;
        long maxSteps = 1_000_000L;

        Interpreter(ScriptHost host) {
            this.host = host;
        }

        void tick() {
            if (++steps > maxSteps) throw new ScriptException("Execution step limit exceeded (" + maxSteps + ")");
        }

        Object run(Program program) {
            steps = 0;
            env = globals;
            try {
                for (Stmt stmt : program.body()) stmt.exec(this);
                return null;
            } catch (ReturnSignal signal) {
                return signal.value;
            }
        }

        void pushScope() {
            env = new Env(env);
        }

        void popScope() {
            env = env.parent;
        }

        void execBlock(List<Stmt> body) {
            pushScope();
            try {
                for (Stmt stmt : body) stmt.exec(this);
            } finally {
                popScope();
            }
        }

        Object invoke(String name, List<Object> args) {
            steps = 0;
            env = globals;
            return invokeInternal(name, args);
        }

        Object invokeInternal(String name, List<Object> args) {
            FuncDecl function = functions.get(name);
            if (function != null) return callFunction(function, args);
            ScriptCallable nativeFn = natives.get(name);
            if (nativeFn != null) {
                try {
                    return nativeFn.call(args);
                } catch (ScriptException e) {
                    throw e;
                } catch (RuntimeException e) {
                    throw new ScriptException("Native function '" + name + "' failed: " + e.getMessage());
                }
            }
            throw new ScriptException("Undefined function: " + name);
        }

        private Object callFunction(FuncDecl function, List<Object> args) {
            if (args.size() != function.params().size()) {
                throw new ScriptException("Function '" + function.name() + "' expects " + function.params().size()
                        + " arguments, got " + args.size());
            }
            Env previous = env;
            Env callEnv = new Env(globals);
            for (int i = 0; i < args.size(); i++) callEnv.define(function.params().get(i), args.get(i));
            env = callEnv;
            try {
                for (Stmt stmt : function.body()) stmt.exec(this);
                return null;
            } catch (ReturnSignal signal) {
                return signal.value;
            } finally {
                env = previous;
            }
        }

        static boolean truthy(Object value) {
            if (value == null) return false;
            if (value instanceof Boolean b) return b;
            if (value instanceof Number n) return n.doubleValue() != 0.0;
            if (value instanceof String s) return !s.isEmpty();
            if (value instanceof List<?> list) return !list.isEmpty();
            return true;
        }

        static double number(Object value, String context) {
            if (value instanceof Number n) return n.doubleValue();
            throw new ScriptException(context + " expects a number, got " + typeName(value));
        }

        static String typeName(Object value) {
            if (value == null) return "null";
            if (value instanceof Number) return "number";
            if (value instanceof String) return "string";
            if (value instanceof Boolean) return "boolean";
            if (value instanceof List<?>) return "list";
            return value.getClass().getSimpleName();
        }

        static Object binary(String op, Object left, Object right) {
            switch (op) {
                case "+" -> {
                    if (left instanceof String || right instanceof String) return stringify(left) + stringify(right);
                    return number(left, "+") + number(right, "+");
                }
                case "-" -> {
                    return number(left, "-") - number(right, "-");
                }
                case "*" -> {
                    if (left instanceof String s && right instanceof Number n) return s.repeat(Math.max(0, (int) n.doubleValue()));
                    return number(left, "*") * number(right, "*");
                }
                case "/" -> {
                    double divisor = number(right, "/");
                    if (divisor == 0.0) throw new ScriptException("Division by zero");
                    return number(left, "/") / divisor;
                }
                case "%" -> {
                    double divisor = number(right, "%");
                    if (divisor == 0.0) throw new ScriptException("Modulo by zero");
                    return number(left, "%") % divisor;
                }
                case "==" -> {
                    return valuesEqual(left, right);
                }
                case "!=" -> {
                    return !valuesEqual(left, right);
                }
                case "<", "<=", ">", ">=" -> {
                    int cmp;
                    if (left instanceof String a && right instanceof String b) cmp = a.compareTo(b);
                    else cmp = Double.compare(number(left, op), number(right, op));
                    return switch (op) {
                        case "<" -> cmp < 0;
                        case "<=" -> cmp <= 0;
                        case ">" -> cmp > 0;
                        default -> cmp >= 0;
                    };
                }
                default -> throw new ScriptException("Unknown operator: " + op);
            }
        }

        private static boolean valuesEqual(Object left, Object right) {
            if (left instanceof Number a && right instanceof Number b) return Double.compare(a.doubleValue(), b.doubleValue()) == 0;
            return Objects.equals(left, right);
        }

        static String stringify(Object value) {
            if (value == null) return "null";
            if (value instanceof Number n) {
                double d = n.doubleValue();
                return (d == Math.rint(d) && Math.abs(d) < 1.0e15) ? Long.toString((long) d) : Double.toString(d);
            }
            if (value instanceof List<?> list) {
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < list.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(list.get(i) instanceof String s ? "\"" + s + "\"" : stringify(list.get(i)));
                }
                return sb.append(']').toString();
            }
            return String.valueOf(value);
        }
    }

    private static void registerBuiltins(Interpreter in) {
        in.natives.put("print", args -> {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < args.size(); i++) {
                if (i > 0) sb.append(' ');
                sb.append(Interpreter.stringify(args.get(i)));
            }
            in.output.add(sb.toString());
            return null;
        });
        in.natives.put("len", args -> {
            requireArgs("len", args, 1);
            Object value = args.get(0);
            if (value instanceof String s) return (double) s.length();
            if (value instanceof List<?> list) return (double) list.size();
            throw new ScriptException("len expects a string or list");
        });
        in.natives.put("range", args -> {
            if (args.isEmpty() || args.size() > 3) throw new ScriptException("range expects 1 to 3 arguments");
            double start = args.size() == 1 ? 0 : Interpreter.number(args.get(0), "range");
            double end = args.size() == 1 ? Interpreter.number(args.get(0), "range") : Interpreter.number(args.get(1), "range");
            double step = args.size() < 3 ? 1 : Interpreter.number(args.get(2), "range");
            if (step == 0) throw new ScriptException("range step must not be zero");
            if (!Double.isFinite(start) || !Double.isFinite(end) || !Double.isFinite(step)) throw new ScriptException("range values must be finite");
            double count = Math.max(0, Math.ceil((end - start) / step));
            if (count > MAX_RANGE_RESULTS) throw new ScriptException("range too large (max " + MAX_RANGE_RESULTS + ")");
            List<Object> values = new ArrayList<>((int) count);
            for (double v = start; step > 0 ? v < end : v > end; v += step) values.add(v);
            return values;
        });
        in.natives.put("str", args -> {
            requireArgs("str", args, 1);
            return Interpreter.stringify(args.get(0));
        });
        in.natives.put("int", args -> {
            requireArgs("int", args, 1);
            Object value = args.get(0);
            if (value instanceof Number n) return (double) (long) n.doubleValue();
            if (value instanceof String s) {
                try {
                    return Double.parseDouble(s.trim());
                } catch (NumberFormatException e) {
                    throw new ScriptException("Cannot convert '" + s + "' to number");
                }
            }
            throw new ScriptException("int expects a number or string");
        });
        in.natives.put("float", in.natives.get("int"));
        in.natives.put("abs", args -> {
            requireArgs("abs", args, 1);
            return Math.abs(Interpreter.number(args.get(0), "abs"));
        });
        in.natives.put("min", args -> {
            if (args.isEmpty()) throw new ScriptException("min expects at least one argument");
            double best = Interpreter.number(args.get(0), "min");
            for (int i = 1; i < args.size(); i++) best = Math.min(best, Interpreter.number(args.get(i), "min"));
            return best;
        });
        in.natives.put("max", args -> {
            if (args.isEmpty()) throw new ScriptException("max expects at least one argument");
            double best = Interpreter.number(args.get(0), "max");
            for (int i = 1; i < args.size(); i++) best = Math.max(best, Interpreter.number(args.get(i), "max"));
            return best;
        });
        in.natives.put("clamp", args -> {
            requireArgs("clamp", args, 3);
            double value = Interpreter.number(args.get(0), "clamp");
            double low = Interpreter.number(args.get(1), "clamp");
            double high = Interpreter.number(args.get(2), "clamp");
            if (low > high) throw new ScriptException("clamp lower bound exceeds upper bound");
            return Math.max(low, Math.min(high, value));
        });
        in.natives.put("append", args -> {
            requireArgs("append", args, 2);
            if (!(args.get(0) instanceof List<?>)) throw new ScriptException("append expects a list as first argument");
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) args.get(0);
            list.add(args.get(1));
            return list;
        });
        in.natives.put("host", args -> {
            if (args.isEmpty() || !(args.get(0) instanceof String functionName)) {
                throw new ScriptException("host expects a function name string as first argument");
            }
            if (in.host == null) throw new ScriptException("host() is unavailable: no ScriptHost was configured");
            return in.host.invoke(functionName, args.subList(1, args.size()));
        });
    }

    private static void requireArgs(String name, List<Object> args, int count) {
        if (args.size() != count) throw new ScriptException(name + " expects " + count + " argument(s), got " + args.size());
    }
}
