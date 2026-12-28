package com.legend.integration;
import com.legend.Compiler; import com.legend.compiler.element.*; import com.legend.compiler.spec.*; import java.util.*; import com.legend.testing.TypedCode;
public final class Two { public static void main(String[] a) throws Exception {
    ModelContext ctx = Compiler.buildModel(Compiler.parseSources(StressCorpus.sources(List.of())).model());
    for (String n : a) { TypedFunction f = ctx.findFunction(n).iterator().next(); String p = f.body().orElse(null) instanceof BodyWriter w ? w.after() : null; System.out.println("== " + n + "\n" + TypedCode.of(ctx, n) + "\n-- parent " + p + "\n" + (p == null ? "" : TypedCode.of(ctx, p))); } } }
