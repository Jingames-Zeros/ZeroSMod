package org.darkoro.zerosmod.vfx.client.vfx;

/**
 * Tiny float math expression evaluator, with no external dependencies.
 * <ul>
 *   <li>Operators: + - * / % ^ and parentheses, unary minus</li>
 *   <li>Variables: <code>p</code> or <code>t</code> (progress 0..1), <code>pi</code>, and the per-instance
 *       variables of {@link VFXParams} (<code>len</code>, <code>lenN</code>, <code>size</code>, <code>charge</code>,
 *       <code>age</code>...), read from the instance being ticked or drawn</li>
 *   <li>Functions: sin cos tan abs sqrt floor ceil fract min max pow clamp lerp smoothstep</li>
 * </ul>
 * Compiled once into a node tree, then evaluated every frame without allocations.
 */
public final class Expression {

    private interface Node {
        float eval(float p);
    }

    private final Node root;
    private final String source;

    private Expression(Node root, String source) {
        this.root = root;
        this.source = source;
    }

    public float eval(float progress) {
        return root.eval(progress);
    }

    @Override
    public String toString() {
        return source;
    }

    /** @throws IllegalArgumentException with the position of the error. */
    public static Expression compile(String source) {
        Parser parser = new Parser(source);
        Node n = parser.parseExpression();
        parser.skipSpaces();
        if (parser.pos < source.length()) {
            throw parser.error("carattere inatteso '" + source.charAt(parser.pos) + "'");
        }
        return new Expression(n, source);
    }

    // ------------------------------------------------------------------

    private static final class Parser {
        final String s;
        int pos = 0;

        Parser(String s) {
            this.s = s;
        }

        IllegalArgumentException error(String msg) {
            return new IllegalArgumentException("expression '" + s + "': " + msg + " (position " + pos + ")");
        }

        void skipSpaces() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
        }

        boolean accept(char c) {
            skipSpaces();
            if (pos < s.length() && s.charAt(pos) == c) {
                pos++;
                return true;
            }
            return false;
        }

        Node parseExpression() {
            Node left = parseTerm();
            while (true) {
                if (accept('+')) {
                    final Node a = left, b = parseTerm();
                    left = new Node() { public float eval(float p) { return a.eval(p) + b.eval(p); } };
                } else if (accept('-')) {
                    final Node a = left, b = parseTerm();
                    left = new Node() { public float eval(float p) { return a.eval(p) - b.eval(p); } };
                } else {
                    return left;
                }
            }
        }

        Node parseTerm() {
            Node left = parseUnary();
            while (true) {
                if (accept('*')) {
                    final Node a = left, b = parseUnary();
                    left = new Node() { public float eval(float p) { return a.eval(p) * b.eval(p); } };
                } else if (accept('/')) {
                    final Node a = left, b = parseUnary();
                    left = new Node() {
                        public float eval(float p) {
                            float d = b.eval(p);
                            return d == 0f ? 0f : a.eval(p) / d;
                        }
                    };
                } else if (accept('%')) {
                    final Node a = left, b = parseUnary();
                    left = new Node() {
                        public float eval(float p) {
                            float d = b.eval(p);
                            return d == 0f ? 0f : a.eval(p) % d;
                        }
                    };
                } else {
                    return left;
                }
            }
        }

        Node parseUnary() {
            if (accept('-')) {
                final Node a = parseUnary();
                return new Node() { public float eval(float p) { return -a.eval(p); } };
            }
            if (accept('+')) return parseUnary();
            return parsePower();
        }

        Node parsePower() {
            Node base = parseAtom();
            if (accept('^')) {
                final Node a = base, b = parseUnary();
                return new Node() { public float eval(float p) { return (float) Math.pow(a.eval(p), b.eval(p)); } };
            }
            return base;
        }

        Node parseAtom() {
            skipSpaces();
            if (pos >= s.length()) throw error("incomplete expression");
            char c = s.charAt(pos);

            if (c == '(') {
                pos++;
                Node n = parseExpression();
                if (!accept(')')) throw error("missing ')'");
                return n;
            }

            if (Character.isDigit(c) || c == '.') {
                int start = pos;
                while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
                final float v;
                try {
                    v = Float.parseFloat(s.substring(start, pos));
                } catch (NumberFormatException e) {
                    throw error("invalid number '" + s.substring(start, pos) + "'");
                }
                return new Node() { public float eval(float p) { return v; } };
            }

            if (Character.isLetter(c) || c == '_') {
                int start = pos;
                while (pos < s.length() && (Character.isLetterOrDigit(s.charAt(pos)) || s.charAt(pos) == '_')) pos++;
                String name = s.substring(start, pos);

                if (accept('(')) {
                    java.util.List<Node> args = new java.util.ArrayList<>();
                    if (!accept(')')) {
                        do {
                            args.add(parseExpression());
                        } while (accept(','));
                        if (!accept(')')) throw error("missing ')' after the arguments of " + name);
                    }
                    return function(name, args);
                }

                switch (name) {
                    case "p":
                    case "t":
                        return new Node() { public float eval(float p) { return p; } };
                    case "pi":
                        return new Node() { public float eval(float p) { return (float) Math.PI; } };
                    default: {
                        final int slot = VFXParams.slot(name);
                        if (slot >= 0) {
                            return new Node() { public float eval(float p) { return VFXParams.read(slot); } };
                        }
                        throw error("unknown variable '" + name + "' (use p, t, pi or one of " + VFXParams.names() + ")");
                    }
                }
            }

            throw error("carattere inatteso '" + c + "'");
        }

        Node function(String name, java.util.List<Node> args) {
            final Node a = args.size() > 0 ? args.get(0) : null;
            final Node b = args.size() > 1 ? args.get(1) : null;
            final Node c = args.size() > 2 ? args.get(2) : null;

            switch (name) {
                case "sin":   need(name, args, 1); return new Node() { public float eval(float p) { return (float) Math.sin(a.eval(p)); } };
                case "cos":   need(name, args, 1); return new Node() { public float eval(float p) { return (float) Math.cos(a.eval(p)); } };
                case "tan":   need(name, args, 1); return new Node() { public float eval(float p) { return (float) Math.tan(a.eval(p)); } };
                case "abs":   need(name, args, 1); return new Node() { public float eval(float p) { return Math.abs(a.eval(p)); } };
                case "sqrt":  need(name, args, 1); return new Node() { public float eval(float p) { return (float) Math.sqrt(Math.max(0f, a.eval(p))); } };
                case "floor": need(name, args, 1); return new Node() { public float eval(float p) { return (float) Math.floor(a.eval(p)); } };
                case "ceil":  need(name, args, 1); return new Node() { public float eval(float p) { return (float) Math.ceil(a.eval(p)); } };
                case "fract": need(name, args, 1); return new Node() {
                    public float eval(float p) { float v = a.eval(p); return v - (float) Math.floor(v); }
                };
                case "min":   need(name, args, 2); return new Node() { public float eval(float p) { return Math.min(a.eval(p), b.eval(p)); } };
                case "max":   need(name, args, 2); return new Node() { public float eval(float p) { return Math.max(a.eval(p), b.eval(p)); } };
                case "pow":   need(name, args, 2); return new Node() { public float eval(float p) { return (float) Math.pow(a.eval(p), b.eval(p)); } };
                case "clamp": need(name, args, 3); return new Node() {
                    public float eval(float p) { return Math.max(b.eval(p), Math.min(c.eval(p), a.eval(p))); }
                };
                case "lerp":  need(name, args, 3); return new Node() {
                    public float eval(float p) { float x = a.eval(p); return x + (b.eval(p) - x) * c.eval(p); }
                };
                case "smoothstep": need(name, args, 3); return new Node() {
                    public float eval(float p) {
                        float e0 = a.eval(p), e1 = b.eval(p);
                        float x = e1 == e0 ? 0f : Math.max(0f, Math.min(1f, (c.eval(p) - e0) / (e1 - e0)));
                        return x * x * (3f - 2f * x);
                    }
                };
                default:
                    throw error("unknown function '" + name + "'");
            }
        }

        void need(String name, java.util.List<Node> args, int n) {
            if (args.size() != n) {
                throw error(name + "() takes " + n + " argument(s), found " + args.size());
            }
        }
    }
}
