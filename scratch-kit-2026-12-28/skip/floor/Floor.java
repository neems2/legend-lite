package com.legend.compiler.spec;
import com.legend.compiler.element.type.*; import com.legend.compiler.spec.typed.*; import java.nio.file.*; import java.util.*;
/** Scratch: what the typed code of a check's functions costs to make anew, node by node, with nothing looked up. */
public final class Floor {
    static long nodes; static final Map<String, Integer> BY = new HashMap<>();
    static TypedSpec again(TypedSpec n) {
        nodes++;
        if (n instanceof TypedNavigate s && s.form() == TypedNavigate.Form.INLINE) {
            TypedNavigate k = (TypedNavigate) n.mapChildren(Floor::again);
            return new TypedNavigate(k.source(), k.alias(), again(k.target()), k.predicate(), k.pairedPredicate(), k.frameName(), k.form(), k.info(), k.routes());
        }
        return switch (n) {
            case TypedVariable v -> new TypedVariable(v.name(), new ExprType(v.info().type(), v.info().multiplicity()));
            case TypedCString c -> new TypedCString(c.value(), new ExprType(c.info().type(), c.info().multiplicity()));
            case TypedTableReference t -> new TypedTableReference(t.store(), t.table(), new ExprType(t.info().type(), t.info().multiplicity()), t.accessor(), t.frame(), t.quotedColumns(), t.call(), t.storedTypes(), t.quotedTable(), t.quotedSchema(), t.key(), t.connectedStore(), t.historyOf(), t.incoming(), t.versions());
            default -> n.mapChildren(Floor::again);
        };
    }
    static void count(TypedSpec n) { BY.merge(n.getClass().getSimpleName(), 1, Integer::sum); n.children().forEach(Floor::count); if (n instanceof TypedNavigate s && s.form() == TypedNavigate.Form.INLINE) count(s.target()); }
    static boolean set(CompiledFunction f) { return f.signature().definition() instanceof com.legend.model.FunctionDefinition d && d.synthesizedFrom() != null && d.synthesizedFrom().relationalLanguage() && d.synthesizedFrom().hat() == com.legend.model.SynthHat.CLASS; }
    public static void main(String[] a) throws Exception {
        String text = Files.readString(Path.of(a[0])); int warm = Integer.parseInt(a[1]);
        Thread t = new Thread(null, () -> { String body = "{\"model\":" + quote(text) + "}";
            for (int r = 0; r < warm; r++) { planner.Boundary.modelCheck("{\"model\":" + quote(text + "\n// " + r + "\n") + "}"); }
            com.legend.error.Skip.keep = true; com.legend.error.Skip.KEPT.clear(); planner.Boundary.modelCheck(body); com.legend.error.Skip.keep = false;
            List<CompiledFunction> all = new ArrayList<>(); for (Object o : com.legend.error.Skip.KEPT) all.add((CompiledFunction) o);
            for (boolean sets : new boolean[]{true, false}) {
                List<TypedSpec> bodies = new ArrayList<>(); for (CompiledFunction f : all) if (set(f) == sets) bodies.addAll(f.body());
                BY.clear(); bodies.forEach(Floor::count); double[] ms = new double[200]; Object keep = null;
                for (int r = 0; r < ms.length; r++) { nodes = 0; List<TypedSpec> out = new ArrayList<>(bodies.size()); long at = System.nanoTime(); for (TypedSpec b : bodies) out.add(again(b)); ms[r] = (System.nanoTime() - at) / 1e6; keep = out; }
                double[] s = Arrays.copyOfRange(ms, 100, 200); Arrays.sort(s);
                System.out.printf(Locale.ROOT, "%s: %d functions, %d nodes, made again in %.2f ms (%s)%n", sets ? "relational sets" : "all else", bodies.size(), nodes, s[50], keep == null);
                BY.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(12).forEach(e -> System.out.print("  " + e.getKey() + " " + e.getValue())); System.out.println();
            } }, "floor", 512L << 20);
        t.start(); t.join();
    }
    static String quote(String s) { StringBuilder b = new StringBuilder(s.length() + s.length() / 16).append('"'); for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); switch (c) { case '"' -> b.append("\\\""); case '\\' -> b.append("\\\\"); case '\n' -> b.append("\\n"); case '\r' -> b.append("\\r"); case '\t' -> b.append("\\t"); default -> { if (c < 32) b.append(String.format("\\u%04x", (int) c)); else b.append(c); } } } return b.append('"').toString(); }
}
