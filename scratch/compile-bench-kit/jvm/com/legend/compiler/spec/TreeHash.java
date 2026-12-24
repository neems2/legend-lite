package com.legend.compiler.spec;

import com.legend.Compiler;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.TypedFunction;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Scratch: every generated function of a model typed whole, one line each: its name and a hash of its typed tree's
 *  text, identities' addresses taken out. For comparing two builds. */
public final class TreeHash {
    public static void main(String[] args) throws Exception {
        ModelContext ctx = Compiler.compileModel(Files.readString(Path.of(args[0])));
        List<String> lines = new ArrayList<>();
        SpecCompiler compiler = new SpecCompiler(ctx);
        int raised = 0;
        long chars = 0;
        List<TypedFunction> fns = new ArrayList<>();
        for (String fqn : ctx.functionFqns()) {
            fns.addAll(ctx.findFunction(fqn));
        }
        for (TypedFunction fn : fns) {
            if (fn.body().isEmpty()) {
                continue;
            }
            String text;
            try {
                CompiledFunction cf = compiler.compile(fn);
                text = String.valueOf(cf.body()).replaceAll("@[0-9a-f]{1,16}", "@");
            } catch (RuntimeException e) {
                raised++;
                text = "RAISED " + e.getClass().getSimpleName() + ": " + e.getMessage();
            }
            chars += text.length();
            lines.add(fn.qualifiedName() + "\t" + fn.parameters().size() + "\t" + Integer.toHexString(text.hashCode()) + "\t" + text.length());
        }
        java.util.Collections.sort(lines);
        Files.write(Path.of(args[1]), lines);
        System.out.println(Path.of(args[0]).getFileName() + ": " + lines.size() + " functions, " + raised + " raised, " + chars + " characters of typed trees");
    }
}
