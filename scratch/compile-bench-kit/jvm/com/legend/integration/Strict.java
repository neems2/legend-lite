package com.legend.integration;

import com.legend.Compiler;
import java.nio.file.Files;
import java.nio.file.Path;

/** Scratch: a model through the strict door, the tolerant door and the check, each answer printed. */
public final class Strict {
    public static void main(String[] args) throws Exception {
        for (String a : args) {
            String text = Files.readString(Path.of(a));
            System.out.println("== " + Path.of(a).getFileName());
            try {
                Compiler.compileModel(text);
                System.out.println("  strict: compiled");
            } catch (RuntimeException e) {
                System.out.println("  strict: " + e.getClass().getSimpleName() + ": " + e.getMessage());
                StackTraceElement[] st = e.getStackTrace();
                for (int i = 0; i < Math.min(5, st.length); i++) System.out.println("      at " + st[i]);
            }
            try {
                var failures = Compiler.compileFailures(text, com.legend.compiler.spec.edition.Edition.LITE);
                for (RuntimeException f : failures) {
                    System.out.println("  failure: " + f.getClass().getSimpleName() + ": " + f.getMessage());
                }
            } catch (RuntimeException e) {
                System.out.println("  failures THREW: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            }
        }
    }
}
