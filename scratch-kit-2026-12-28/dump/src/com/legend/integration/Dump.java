package com.legend.integration;
import com.legend.Compiler; import com.legend.compiler.element.*; import com.legend.compiler.spec.*; import java.util.*; import com.legend.testing.TypedCode;
public final class Dump { public static void main(String[] a) throws Exception {
    ModelContext ctx = Compiler.buildModel(Compiler.parseSources(StressCorpus.sources(List.of())).model()); SpecCompiler c = new SpecCompiler(ctx);
    try (var out = new java.io.PrintWriter(a[0], "UTF-8")) { for (String n : new TreeSet<>(ctx.functionFqns())) if (n.contains("$")) for (TypedFunction f : ctx.findFunction(n)) { String t;
      try { StringBuilder b = new StringBuilder(); for (var s : c.compile(f).body()) b.append(TypedCode.of(s)).append(" ;; "); t = b.toString(); } catch (RuntimeException | AssertionError e) { t = "!! " + e.getMessage(); }
      out.println(n + "\t" + t.replace("\n", " ")); } } } }
