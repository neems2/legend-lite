package com.legend.integration;

import java.nio.file.Files;
import java.nio.file.Path;

/** Scratch: one generated function's typed body; never committed. */
public final class ShowTyped {
    public static void main(String[] args) throws Exception {
        String text = Files.readString(Path.of(args[0]));
        var ctx = com.legend.Compiler.compileModel(text);
        ctx.functionFqns();
        var sc = new com.legend.compiler.spec.SpecCompiler(ctx, com.legend.compiler.spec.edition.Edition.LITE);
        for (int i = 1; i < args.length; i++) {
            for (var tf : ctx.findFunction(args[i])) {
                Object typed = sc.compile(tf);
                System.out.println("== " + args[i] + " -> " + typed.getClass().getName());
                System.out.println(indent(String.valueOf(typed)));
            }
        }
    }

    static String indent(String s) {
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '[') {
                depth++;
                sb.append(c).append('\n').append("  ".repeat(depth));
            } else if (c == ']') {
                depth--;
                sb.append('\n').append("  ".repeat(Math.max(depth, 0))).append(c);
            } else if (c == ',' && i + 1 < s.length() && s.charAt(i + 1) == ' ') {
                sb.append(c).append('\n').append("  ".repeat(depth));
                i++;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
