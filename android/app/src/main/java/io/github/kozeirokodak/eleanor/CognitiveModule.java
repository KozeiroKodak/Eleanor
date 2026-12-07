package io.github.kozeirokodak.eleanor;

import java.util.*;

/** Strict validator for signed declarative cognitive modules (MTP-035 contract). Data only, never executes code. */
final class CognitiveModule {
    static final int CONTRACT_VERSION = 1;
    static final int MAX_STEPS = 4;
    /** Whitelist explicita. Operacoes system.* sao somente leitura (MTP-056/057). Nao ha operacao de escrita. */
    static final Set<String> OPS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "route.deterministic", "route.engine", "engine.generate", "engine.release", "cache.configure",
            "tool.search", "memory.query", "acbe.verify", "verify.decide", "assess.turn", "retry.once",
            "system.identity", "system.modules", "system.engines", "system.memory", "system.network",
            "system.battery", "system.integrations", "system.ota", "system.health")));
    private static final Set<String> TOP = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "contract", "contract_version", "module_id", "revision", "compat", "steps", "limits", "rollback")));
    /** Native ceilings. A module may only lower a value, never exceed the range. */
    private static final Map<String,int[]> RANGES = new HashMap<>();
    static {
        RANGES.put("threads", new int[]{1, 4});
        RANGES.put("context", new int[]{512, 1024});
        RANGES.put("batch", new int[]{32, 128});
        RANGES.put("output_tokens", new int[]{32, 512});
        RANGES.put("evidence_bytes", new int[]{128, 480});
        RANGES.put("tool_timeout_ms", new int[]{1000, 15000});
        RANGES.put("total_wall_ms", new int[]{5000, 60000});
        RANGES.put("memory_turns", new int[]{0, 4});
    }

    private CognitiveModule() {}

    /** Validates a module. signatureVerified must come from the existing release signing check; this method never accepts unsigned input. */
    static Map<String,Object> validate(String json, boolean signatureVerified, int coreVersion) {
        if (!signatureVerified) throw iae("signature");
        Map<String,Object> m = asMap(Json.parse(json));
        for (String k : m.keySet()) if (!TOP.contains(k)) throw iae("unknown_key:" + k);
        if (!"eleanor.cognitive.module".equals(m.get("contract"))) throw iae("contract");
        if (integer(m, "contract_version") != CONTRACT_VERSION) throw iae("contract_version");
        str(m, "module_id");
        if (integer(m, "revision") < 1) throw iae("revision");
        Map<String,Object> compat = obj(m, "compat");
        int min = integer(compat, "min_core"), max = integer(compat, "max_core");
        if (min > max || coreVersion < min || coreVersion > max) throw iae("core_version");
        for (Object op : list(compat, "required_ops")) if (!OPS.contains(op)) throw iae("unknown_op:" + op);
        List<Object> steps = list(m, "steps");
        if (steps.isEmpty() || steps.size() > MAX_STEPS) throw iae("steps");
        for (Object o : steps) {
            Map<String,Object> st = asMap(o);
            for (String k : st.keySet()) if (!"op".equals(k) && !"args".equals(k)) throw iae("step_key:" + k);
            Object op = st.get("op");
            if (!(op instanceof String) || !OPS.contains(op)) throw iae("unknown_op:" + op);
            if (st.containsKey("args")) asMap(st.get("args"));
        }
        Map<String,Object> limits = obj(m, "limits");
        for (String k : limits.keySet()) {
            int[] r = RANGES.get(k);
            if (r == null) throw iae("unknown_limit:" + k);
            int v = integer(limits, k);
            if (v < r[0] || v > r[1]) throw iae("out_of_range:" + k);
        }
        if (!Boolean.TRUE.equals(obj(m, "rollback").get("keep_previous_verified"))) throw iae("rollback");
        return m;
    }

    private static IllegalArgumentException iae(String m) { return new IllegalArgumentException(m); }

    @SuppressWarnings("unchecked")
    private static Map<String,Object> asMap(Object v) {
        if (!(v instanceof Map)) throw iae("object");
        return (Map<String,Object>) v;
    }

    private static Map<String,Object> obj(Map<String,Object> m, String k) {
        if (!(m.get(k) instanceof Map)) throw iae("object:" + k);
        return asMap(m.get(k));
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Map<String,Object> m, String k) {
        if (!(m.get(k) instanceof List)) throw iae("list:" + k);
        return (List<Object>) m.get(k);
    }

    private static String str(Map<String,Object> m, String k) {
        Object v = m.get(k);
        if (!(v instanceof String) || ((String) v).isEmpty()) throw iae("string:" + k);
        return (String) v;
    }

    private static int integer(Map<String,Object> m, String k) {
        Object v = m.get(k);
        if (!(v instanceof Double)) throw iae("int:" + k);
        double d = (Double) v;
        if (d != Math.rint(d)) throw iae("int:" + k);
        return (int) d;
    }

    /** Minimal strict JSON reader: rejects duplicate keys, trailing data, control characters and malformed numbers. */
    static final class Json {
        private final String s;
        private int i;
        private Json(String s) { this.s = s; }

        static Object parse(String s) {
            Json p = new Json(s);
            p.ws();
            Object v = p.value();
            p.ws();
            if (p.i != s.length()) throw iae("trailing");
            return v;
        }

        private void ws() { while (i < s.length() && " \t\r\n".indexOf(s.charAt(i)) >= 0) i++; }

        private Object value() {
            if (i >= s.length()) throw iae("eof");
            char c = s.charAt(i);
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (c == 't') return lit("true", Boolean.TRUE);
            if (c == 'f') return lit("false", Boolean.FALSE);
            if (c == 'n') return lit("null", null);
            return number();
        }

        private Object lit(String w, Object v) {
            if (!s.startsWith(w, i)) throw iae("literal");
            i += w.length();
            return v;
        }

        private Map<String,Object> object() {
            i++;
            Map<String,Object> m = new LinkedHashMap<>();
            ws();
            if (peek('}')) { i++; return m; }
            while (true) {
                ws();
                if (!peek('"')) throw iae("key");
                String k = string();
                ws();
                expect(':');
                ws();
                if (m.containsKey(k)) throw iae("duplicate:" + k);
                m.put(k, value());
                ws();
                if (peek(',')) { i++; continue; }
                expect('}');
                return m;
            }
        }

        private List<Object> array() {
            i++;
            List<Object> l = new ArrayList<>();
            ws();
            if (peek(']')) { i++; return l; }
            while (true) {
                ws();
                l.add(value());
                ws();
                if (peek(',')) { i++; continue; }
                expect(']');
                return l;
            }
        }

        private String string() {
            expect('"');
            StringBuilder b = new StringBuilder();
            while (true) {
                if (i >= s.length()) throw iae("string");
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c < 0x20) throw iae("control");
                if (c != '\\') { b.append(c); continue; }
                if (i >= s.length()) throw iae("escape");
                char e = s.charAt(i++);
                switch (e) {
                    case '"': b.append('"'); break;
                    case '\\': b.append('\\'); break;
                    case '/': b.append('/'); break;
                    case 'n': b.append('\n'); break;
                    case 't': b.append('\t'); break;
                    case 'r': b.append('\r'); break;
                    case 'u':
                        if (i + 4 > s.length()) throw iae("unicode");
                        try { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); }
                        catch (NumberFormatException ex) { throw iae("unicode"); }
                        i += 4;
                        break;
                    default: throw iae("escape");
                }
            }
        }

        private Double number() {
            int st = i;
            if (peek('-')) i++;
            while (i < s.length() && (Character.isDigit(s.charAt(i)) || ".eE+-".indexOf(s.charAt(i)) >= 0)) i++;
            if (st == i) throw iae("value");
            try { return Double.valueOf(s.substring(st, i)); }
            catch (NumberFormatException e) { throw iae("number"); }
        }

        private boolean peek(char c) { return i < s.length() && s.charAt(i) == c; }

        private void expect(char c) {
            if (!peek(c)) throw iae("expected " + c);
            i++;
        }
    }
}
