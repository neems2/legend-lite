import java.nio.file.*; import java.util.*; import jdk.jfr.consumer.*;
/** Shares <a.jfr> <ms a> <b.jfr> <ms b> <top>: each method's inclusive ms an edit in a and in b, by the size of the difference. */
public class Shares {
  static Map<String, Double> of(String f, double ms) throws Exception { Map<String, Integer> n = new HashMap<>(); int[] all = {0};
    try (RecordingFile r = new RecordingFile(Path.of(f))) { while (r.hasMoreEvents()) { RecordedEvent e = r.readEvent(); if (!e.getEventType().getName().equals("jdk.ExecutionSample") || e.getStackTrace() == null) continue;
      Set<String> seen = new HashSet<>(); boolean ours = false; for (RecordedFrame x : e.getStackTrace().getFrames()) { String c = x.getMethod().getType().getName(); if (c.equals("Loop")) ours = true; seen.add(c.replaceAll("^com\\.legend\\.", "").replaceAll("\\$\\$Lambda.*", "-lambda") + "." + x.getMethod().getName()); }
      if (!ours) continue; all[0]++; for (String s : seen) n.merge(s, 1, Integer::sum); } }
    Map<String, Double> out = new HashMap<>(); n.forEach((k, v) -> out.put(k, v * ms / all[0])); System.out.println(f.replaceAll(".*/", "") + " samples " + all[0]); return out; }
  public static void main(String[] a) throws Exception { var x = of(a[0], Double.parseDouble(a[1])); var y = of(a[2], Double.parseDouble(a[3])); Set<String> k = new HashSet<>(x.keySet()); k.addAll(y.keySet());
    k.stream().sorted(Comparator.comparingDouble(s -> -Math.abs(y.getOrDefault(s, 0.0) - x.getOrDefault(s, 0.0)))).limit(Integer.parseInt(a[4])).forEach(s -> System.out.printf("%7.1f %7.1f %+7.1f  %s%n", x.getOrDefault(s, 0.0), y.getOrDefault(s, 0.0), y.getOrDefault(s, 0.0) - x.getOrDefault(s, 0.0), s)); } }
