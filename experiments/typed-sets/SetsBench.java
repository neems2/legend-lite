package com.legend.compiler.spec;

/** Spike tool, not for merge: lite's model check timed over one model text, then the shadow check's counts. */
public final class SetsBench {
    public static void main(String[] args) throws Exception {
        String text = java.nio.file.Files.readString(java.nio.file.Path.of(args[0]));
        int reps = Integer.parseInt(args[1]);
        long[] ms = new long[reps];
        int failures = -1;
        for (int i = 0; i < reps; i++) {
            long t = System.nanoTime();
            failures = com.legend.Compiler.compileFailures(text + "\n// run " + i + "\n",
                    com.legend.compiler.spec.edition.Edition.LITE).size();
            ms[i] = (System.nanoTime() - t) / 1_000_000;
        }
        long[] warm = java.util.Arrays.copyOfRange(ms, reps / 2, reps);
        java.util.Arrays.sort(warm);
        System.out.println("failures " + failures + "; first " + ms[0] + " ms, warm median " + warm[warm.length / 2]
                + " ms, fastest " + warm[0] + " ms");
        SpecCompiler.SHADOW_STATS.forEach((k, v) -> System.out.println(v + "\t" + k));
        com.legend.model.SetBody.REFUSED.forEach((k, v) -> System.out.println(v / reps + "\twritten: " + k));
    }
}
