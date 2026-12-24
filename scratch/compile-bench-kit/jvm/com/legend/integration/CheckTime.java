package com.legend.integration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Scratch: the Studio's whole check (lite's edition) timed; never committed. usage: CheckTime <warm> <runs> <model>... */
public final class CheckTime {
    public static void main(String[] args) throws Exception {
        int warm = Integer.parseInt(args[0]);
        int runs = Integer.parseInt(args[1]);
        for (int m = 2; m < args.length; m++) {
            String text = Files.readString(Path.of(args[m]));
            List<String> errors = List.of();
            for (int i = 0; i < warm; i++) {
                errors = com.legend.Compiler.compileErrors(text);
            }
            double[] ms = new double[runs];
            for (int i = 0; i < runs; i++) {
                long t = System.nanoTime();
                errors = com.legend.Compiler.compileErrors(text);
                ms[i] = (System.nanoTime() - t) / 1e6;
            }
            Arrays.sort(ms);
            System.out.println(String.format(Locale.ROOT, "%s: whole check best %.1f ms, median %.1f ms over %d runs; %d errors, hash %08x",
                    Path.of(args[m]).getFileName(), ms[0], ms[runs / 2], runs, errors.size(), String.join("\n", errors).hashCode()));
        }
    }
}
