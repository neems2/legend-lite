package com.legend.integration; import com.legend.Compiler; import com.legend.compiler.element.*; import com.legend.compiler.spec.*; import com.legend.compiler.spec.typed.*; import java.util.*;
public final class Ident {
  static void walk(Object o, String path, IdentityHashMap<Object,String> ids, IdentityHashMap<Object,Boolean> seen) throws Exception {
    if (o == null || seen.put(o, true) != null) return;
    if (o instanceof TypedNewInstance m) ids.put(m.evaluation().origin(), path + " new " + m.classFqn());
    if (o instanceof TypedCopyInstance m) ids.put(m.evaluation().origin(), path + " copy");
    if (o instanceof TypedUserCall m && m.origin() != null) ids.put(m.origin(), path + " call " + m.callee().qualifiedName());
    if (o instanceof List<?> l) { int i = 0; for (Object x : l) walk(x, path + "[" + i++ + "]", ids, seen); return; }
    if (o instanceof Map<?,?> l) { for (var e : l.entrySet()) walk(e.getValue(), path + "{" + e.getKey() + "}", ids, seen); return; }
    if (o instanceof Optional<?> l) { walk(l.orElse(null), path, ids, seen); return; }
    if (o.getClass().isRecord() && o.getClass().getName().contains("typed.Typed")) for (var c : o.getClass().getRecordComponents()) { c.getAccessor().setAccessible(true); if (!c.getName().equals("info") && !c.getName().equals("callee")) walk(c.getAccessor().invoke(o), path + "." + c.getName(), ids, seen); }
  }
  public static void main(String[] a) throws Exception {
    ModelContext ctx = Compiler.buildModel(Compiler.parseSources(StressCorpus.sources(List.of())).model());
    SpecCompiler c = new SpecCompiler(ctx); String[] n = {"agencylending::AgencylendingMapping$class$agencylending::CollateralScheduleItem", "agencylending::AgencylendingMapping$class$agencylending::AssetClassCap"};
    IdentityHashMap<Object,String> p = new IdentityHashMap<>(), q = new IdentityHashMap<>();
    walk(c.compile(ctx.findFunction(n[0]).iterator().next()).body(), "", p, new IdentityHashMap<>()); walk(c.compile(ctx.findFunction(n[1]).iterator().next()).body(), "", q, new IdentityHashMap<>());
    p.forEach((k,v) -> { if (q.containsKey(k)) System.out.println("parent " + v + "\nchild  " + q.get(k)); });
  }
}
