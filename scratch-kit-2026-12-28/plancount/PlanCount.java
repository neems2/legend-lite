import java.lang.reflect.*; import java.nio.file.*; import java.util.*;
public final class PlanCount {
    static String quote(String s) { StringBuilder b = new StringBuilder("\""); for (char c : s.toCharArray()) { switch (c) { case '"' -> b.append("\\\""); case '\\' -> b.append("\\\\"); case '\n' -> b.append("\\n"); default -> b.append(c); } } return b.append('"').toString(); }
    static long[] sums(Map<String,Integer> ids) { long own = 0, java = 0; for (var e : ids.entrySet()) { long n = Work.N[e.getValue()]; if (e.getKey().startsWith("own ")) own += n; else java += n; } return new long[] {own, java}; }
    public static void main(String[] a) throws Exception {
        Field f = Work.class.getDeclaredField("IDS"); f.setAccessible(true);
        @SuppressWarnings("unchecked") Map<String,Integer> ids = (Map<String,Integer>) f.get(null);
        String model = Files.readString(Path.of(a[0]));
        planner.Boundary.holdModel(model + "\n");
        Arrays.fill(Work.N, 0); int h = planner.Boundary.holdModel(model); long[] held = sums(ids); if (a.length > 1 && a[1].startsWith("out=")) { List<String> o = new ArrayList<>(List.of("bytes allocated\t0")); ids.forEach((n, id) -> { if (Work.N[id] > 0) o.add(n + "\t" + Work.N[id]); }); Files.write(Path.of(a[1].substring(4)), o); }
        String[] qs = {
            "|#>{risk::Ref.trades}#->filter(x|$x.desk == 'FX')->groupBy(~[region], ~[total:x|$x.notional:y|$y->sum(), n:x|$x.id:y|$y->count()])->sort(~region->ascending())",
            "|#>{risk::Ref.trades}#->groupBy(~[desk, region], ~[total:x|$x.notional:y|$y->sum()])->sort([~desk->ascending(), ~region->ascending()])" };
        System.out.printf("hold the model: %,d own %,d java%n", held[0], held[1]);
        for (String q : qs) {
            String parsed = planner.Boundary.queryParse("{\"text\":" + quote(q) + "}");
            if (a.length > 1 && a[1].equals("show")) System.out.println(parsed.substring(0, Math.min(300, parsed.length())));
            int at = parsed.indexOf("{\"_type\""); String lambda = at < 0 ? parsed : parsed.substring(at, parsed.lastIndexOf('}'));
            String req = "{\"query\":" + lambda + ",\"runtime\":\"risk::RT\"}"; String ans = null; long bytes = 0;
            var t = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
            for (int i = 0; i < 2; i++) { Arrays.fill(Work.N, 0); long b0 = t.getCurrentThreadAllocatedBytes(); ans = planner.Boundary.queryPlanHeld(h, req); bytes = t.getCurrentThreadAllocatedBytes() - b0; }
            long[] s = sums(ids); System.out.printf("plan a query: %,d own %,d java %,d bytes; answer %d chars %s%n", s[0], s[1], bytes, ans.length(), ans.contains("\"error\"") ? ans.substring(0, 160) : Integer.toHexString(ans.hashCode()));
        }
    }
}
