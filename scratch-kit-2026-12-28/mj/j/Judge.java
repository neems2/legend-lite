import java.nio.file.*; import java.util.*;
/** For each model and edition: what a compile refuses, in order, word for word. */
public class Judge {
  public static void main(String[] a) throws Exception {
    Class<?> ed = Class.forName("com.legend.compiler.spec.edition.Edition");
    var m = com.legend.Compiler.class.getMethod("compileFailures", String.class, ed);
    for (String f : a) {
      String s = Files.readString(Path.of(f));
      for (String e : List.of("LITE", "PURE", "ENGINE")) {
        String r;
        try {
          StringBuilder b = new StringBuilder();
          for (Object x : (List<?>) m.invoke(null, s, ed.getField(e).get(null))) {
            Throwable t = (Throwable) x;
            b.append("\n    ").append(t.getClass().getSimpleName()).append(": ").append(String.valueOf(t.getMessage()).replaceAll("\\s+", " "));
          }
          r = b.length() == 0 ? " ok" : b.toString();
        } catch (java.lang.reflect.InvocationTargetException t) { r = " raised " + t.getCause(); }
        System.out.println(Path.of(f).getFileName() + " " + e + r);
      }
    }
  }
}
