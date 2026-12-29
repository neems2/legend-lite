import com.legend.Compiler;
import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.*;
/** Runs each association of each model, both ways, on rows, against pairs made apart from it. A model says its pairs in SQL
 *  (//@ m::P.firm: SELECT owner's n, target's n ...), or they are P.fk = F.id over the rows each class answers alone. */
public class Data {
    static final Pattern ASSOC = Pattern.compile("(?m)^\\s*Association ([\\w:]+)\\s*\\{\\s*(\\w+):\\s*([\\w:]+)\\[([^\\]]*)\\];\\s*(\\w+):\\s*([\\w:]+)\\[([^\\]]*)\\];?\\s*\\}");
    static final Map<String, Integer> tally = new TreeMap<>(); static boolean show;
    public static void main(String[] a) throws Exception {
        show = System.getenv("SHOW") != null;
        for (String f : a) {
            String text = Files.readString(Path.of(f)), name = Path.of(f).getFileName().toString();
            String model = text.lines().filter(l -> !l.startsWith("//@") && !l.startsWith("//!") && !l.startsWith("//?")).collect(Collectors.joining("\n"));
            Sessions.Session c = LaneFloor.backend().openSession();
            try (Fixture x = Fixture.on(c)) {
                Matcher t = Pattern.compile("Table (\\w+)\\s*\\(((?:[^()]|\\([^()]*\\))*)\\)").matcher(text);
                while (t.find()) { x.execute("CREATE TABLE " + t.group(1) + " (" + t.group(2) + ")"); rows(x, t.group(1), t.group(2)); }
                text.lines().filter(l -> l.startsWith("//!")).forEach(l -> x.execute(l.substring(3).trim()));
                Matcher s = ASSOC.matcher(text);
                while (s.find()) {
                    ask(name, x, c, text, model, s.group(6), s.group(2), s.group(3), !s.group(4).endsWith("*"));
                    ask(name, x, c, text, model, s.group(3), s.group(5), s.group(6), !s.group(7).endsWith("*"));
                }
                if (text.contains("//@ ")) deep(name, x, c, text, model);
                for (Matcher q = Pattern.compile("(?m)^//\\? (.*)$").matcher(text); q.find();) {
                    String out; try { List<String> r = new ArrayList<>(); for (List<String> l : table(model, q.group(1), c)) r.add(String.join(" ", l)); if (!q.group(1).contains("sort")) Collections.sort(r); out = r.toString(); } catch (Throwable e) { out = msg(e); if (System.getProperty("stack") != null) for (int i = 0; i < Math.min(Integer.getInteger("stack"), e.getStackTrace().length); i++) System.out.println("    at " + e.getStackTrace()[i]); }
                    System.out.println("ASK " + name + " " + q.group(1) + "\t" + out.substring(0, Math.min(out.length(), 500)));
                }
            } finally { c.close(); }
        }
        System.out.println("TALLY " + tally);
        System.exit(0);
    }
    static void rows(Fixture x, String table, String cols) {
        String[] cs = cols.split(",(?![^(]*\\))"); boolean f = table.startsWith("F") || table.startsWith("Z");
        String[] keys = f ? new String[] {"1", "2", "3", "NULL"} : new String[] {"1", "2", "2", "NULL", "9"};
        for (int i = 0; i < keys.length; i++) {
            List<String> v = new ArrayList<>();
            for (int k = 0; k < cs.length; k++) { String d = cs[k].trim(); v.add(k == 0 ? "" + (i + 1) : d.contains("VARCHAR") ? "'" + table + (char) ('a' + i) + "'" : keys[i]); }
            x.execute("INSERT INTO " + table + " VALUES (" + String.join(", ", v) + ")");
        }
    }
    static List<List<String>> table(String model, String q, Sessions.Session c) {
        List<List<String>> out = new ArrayList<>();
        for (Object r : (List<?>) Lean.run(model, q, "m::RT", c).rows()) { List<String> l = new ArrayList<>(); for (Object v : cells(r)) l.add(String.valueOf(v)); out.add(l); }
        return out;
    }
    static Iterable<?> cells(Object r) { if (r instanceof Iterable<?> i) return i; try { return (Iterable<?>) r.getClass().getMethod("values").invoke(r); } catch (ReflectiveOperationException e) { throw new IllegalStateException(r.getClass() + " " + r); } }
    static void ask(String name, Fixture x, Sessions.Session c, String text, String model, String owner, String p, String target, boolean one) {
        String at = name + " " + owner + "." + p; List<List<String>> owners, pairs;
        try {
            Matcher said = Pattern.compile("(?m)^//@ " + owner + "\\." + p + ": (.*)$").matcher(text);
            if (said.find()) { owners = table(model, "|" + owner + ".all()->project(~[n: x|$x.n])", c); pairs = x.rows(said.group(1)).stream().map(r -> r.stream().map(String::valueOf).toList()).toList(); }
            else {
                boolean fromP = owner.equals("m::P"); String ok = fromP ? "fk" : "id", tk = fromP ? "id" : "fk";
                List<List<String>> os = table(model, "|" + owner + ".all()->project(~[n: x|$x.n, k: x|$x." + ok + "])", c), ts = table(model, "|" + target + ".all()->project(~[n: x|$x.n, k: x|$x." + tk + "])", c);
                owners = os.stream().map(o -> List.of(o.get(0))).toList(); pairs = new ArrayList<>();
                for (var o : os) for (var t : ts) if (!o.get(1).equals("null") && o.get(1).equals(t.get(1))) pairs.add(List.of(o.get(0), t.get(0)));
            }
        } catch (RuntimeException e) { count(at, "a class alone", "refused", msg(e)); return; }
        Map<String, List<String>> by = new TreeMap<>(); for (var o : owners) by.put(o.get(0), new ArrayList<>()); for (var q : pairs) by.computeIfAbsent(q.get(0), k -> new ArrayList<>()).add(q.get(1));
        List<String> flat = new ArrayList<>(), some = new ArrayList<>(), counts = new ArrayList<>(), tree = new ArrayList<>();
        by.forEach((o, ts) -> { Collections.sort(ts); if (ts.isEmpty()) flat.add(o + ">null"); else { some.add(o); ts.forEach(t -> flat.add(o + ">" + t)); } counts.add(o + ">" + ts.size()); tree.add(o + ">" + ts); });
        run(at, "project", flat, () -> table(model, "|" + owner + ".all()->project(~[n: x|$x.n, l: x|$x." + p + ".n])", c).stream().map(r -> r.get(0) + ">" + r.get(1)).sorted().toList());
        run(at, "filter", some, () -> table(model, "|" + owner + ".all()->filter(x|$x." + p + "->exists(y|$y.n->isNotEmpty()))->project(~[n: x|$x.n])", c).stream().map(r -> r.get(0)).sorted().toList());
        if (!one) run(at, "count", counts, () -> table(model, "|" + owner + ".all()->project(~[n: x|$x.n, c: x|$x." + p + "->count()])", c).stream().map(r -> r.get(0) + ">" + r.get(1)).sorted().toList());
        String g = "#{" + owner + "{n," + p + "{n}}}#";
        boolean several = by.values().stream().anyMatch(v -> v.size() > 1);
        if (!one || !several) run(at, "fetch", tree, () -> { String j = Lean.run(model, "|" + owner + ".all()->graphFetch(" + g + ")->serialize(" + g + ")", "m::RT", c).text().replace("\\\"", "\""); List<String> o = new ArrayList<>(); Matcher m = Pattern.compile("\\{\"n\":\"?(\\w+)\"?,\"" + p + "\":(null|\\[[^\\]]*\\]|\\{[^}]*\\})\\}").matcher(j); while (m.find()) { List<String> in = new ArrayList<>(); Matcher k = Pattern.compile("\"n\":\"?(\\w+)").matcher(m.group(2)); while (k.find()) in.add(k.group(1)); Collections.sort(in); o.add(m.group(1) + ">" + in); } Collections.sort(o); return o; });
    }
    /** Two steps: what the first leads to, then what these lead to. */
    static void deep(String name, Fixture x, Sessions.Session c, String text, String model) {
        List<String[]> ends = new ArrayList<>(); Matcher s = ASSOC.matcher(text);
        while (s.find()) { ends.add(new String[] {s.group(6), s.group(2), s.group(3), s.group(5)}); ends.add(new String[] {s.group(3), s.group(5), s.group(6), s.group(2)}); }
        for (String[] a : ends) for (String[] b : ends) {
            if (!a[2].equals(b[0]) || a[3].equals(b[1])) continue;
            Matcher p = Pattern.compile("(?m)^//@ " + a[0] + "\\." + a[1] + ": (.*)$").matcher(text), q = Pattern.compile("(?m)^//@ " + b[0] + "\\." + b[1] + ": (.*)$").matcher(text);
            if (!p.find() || !q.find()) continue;
            String at = name + " " + a[0] + "." + a[1] + "." + b[1];
            List<List<String>> ps = x.rows(p.group(1)).stream().map(r -> r.stream().map(String::valueOf).toList()).toList(), qs = x.rows(q.group(1)).stream().map(r -> r.stream().map(String::valueOf).toList()).toList(), os;
            try { os = table(model, "|" + a[0] + ".all()->project(~[n: x|$x.n])", c); } catch (RuntimeException e) { continue; }
            List<String> want = new ArrayList<>();
            for (var o : os) { var ts = ps.stream().filter(r -> r.get(0).equals(o.get(0))).toList(); if (ts.isEmpty()) want.add(o.get(0) + ">null"); for (var t : ts) { var us = qs.stream().filter(r -> r.get(0).equals(t.get(1))).toList(); if (us.isEmpty()) want.add(o.get(0) + ">null"); for (var u : us) want.add(o.get(0) + ">" + u.get(1)); } }
            Set<String> tw = new TreeSet<>(); for (var o : os) { StringBuilder t1 = new StringBuilder(); ps.stream().filter(r -> r.get(0).equals(o.get(0))).map(r -> r.get(1)).sorted().forEach(m -> t1.append(m).append(qs.stream().filter(r -> r.get(0).equals(m)).map(r -> r.get(1)).sorted().toList())); tw.add(o.get(0) + ">" + t1); }
            String g3 = "#{" + a[0] + "{n," + a[1] + "{n," + b[1] + "{n}}}}#";
            run(at, "tree", new ArrayList<>(tw), () -> { Object v = json(Lean.run(model, "|" + a[0] + ".all()->graphFetch(" + g3 + ")->serialize(" + g3 + ")", "m::RT", c).text()); Set<String> o = new TreeSet<>(); for (Object e : many(v)) { TreeMap<String, String> in = new TreeMap<>(); for (Object m : many(((Map<?, ?>) e).get(a[1]))) in.put(String.valueOf(((Map<?, ?>) m).get("n")), many(((Map<?, ?>) m).get(b[1])).stream().map(u -> String.valueOf(((Map<?, ?>) u).get("n"))).sorted().toList().toString()); StringBuilder t1 = new StringBuilder(); in.forEach((k, l) -> t1.append(k).append(l)); o.add(((Map<?, ?>) e).get("n") + ">" + t1); } return new ArrayList<>(o); });
            run(at, "deep", want, () -> table(model, "|" + a[0] + ".all()->project(~[n: x|$x.n, l: x|$x." + a[1] + "." + b[1] + ".n])", c).stream().map(r -> r.get(0) + ">" + r.get(1)).sorted().toList());
        }
    }
    static Object json(String t) { int[] at = {0}; return val(t, at); }
    static void ws(String t, int[] i) { while (i[0] < t.length() && Character.isWhitespace(t.charAt(i[0]))) i[0]++; }
    static Object val(String t, int[] i) {
        ws(t, i); char c = t.charAt(i[0]);
        if (c == '{') { Map<String, Object> m = new LinkedHashMap<>(); i[0]++; ws(t, i); while (t.charAt(i[0]) != '}') { String k = (String) val(t, i); ws(t, i); i[0]++; m.put(k, val(t, i)); ws(t, i); if (t.charAt(i[0]) == ',') { i[0]++; ws(t, i); } } i[0]++; return m; }
        if (c == '[') { List<Object> l = new ArrayList<>(); i[0]++; ws(t, i); while (t.charAt(i[0]) != ']') { l.add(val(t, i)); ws(t, i); if (t.charAt(i[0]) == ',') i[0]++; ws(t, i); } i[0]++; return l; }
        if (c == '"') { int e = t.indexOf('"', i[0] + 1); String v = t.substring(i[0] + 1, e); i[0] = e + 1; return v; }
        int b = i[0]; while (i[0] < t.length() && ",]}".indexOf(t.charAt(i[0])) < 0) i[0]++; String v = t.substring(b, i[0]).trim(); return v.equals("null") ? null : v;
    }
    static List<?> many(Object v) { return v == null ? List.of() : v instanceof List<?> l ? l : List.of(v); }
    static void run(String at, String what, List<String> want, java.util.function.Supplier<List<String>> got) {
        Collections.sort(want);
        try { List<String> g = got.get(); if (g.equals(want)) count(at, what, "right", "" + want.size()); else count(at, what, "WRONG", "want " + want + " got " + g); }
        catch (RuntimeException e) { count(at, what, "refused", msg(e)); }
    }
    static void count(String at, String what, String verdict, String more) { tally.merge(what + " " + verdict, 1, Integer::sum); if (show || verdict.equals("WRONG")) System.out.println(at + " " + what + " " + verdict + " " + (more.length() > 420 ? more.substring(0, 420) : more)); }
    static String msg(Throwable e) { return e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()).replace('\n', ' '); }
}
