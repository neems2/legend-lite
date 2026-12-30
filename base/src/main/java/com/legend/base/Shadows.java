// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.base;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.ConcurrentHashMap;

/** SPIKE, not for merge: the old road's statement kept beside the new road's, so a run can compare their rows. */
public final class Shadows {
    private static final @Nullable String DIR = System.getProperty("legend.planroad.shadow");
    public static final boolean ON = DIR != null;
    private static final ThreadLocal<java.util.List<String>> REC = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> OLD = new ThreadLocal<>();
    private static final ConcurrentHashMap<String, String> TEXTS = new ConcurrentHashMap<>();

    private Shadows() {
    }

    /** Whether a plan is being made for the comparison: nothing inside it starts another. */
    public static boolean busy() {
        return REC.get() != null;
    }

    /** {@code f} run with every statement it renders noted in {@code into}, in order. */
    public static <T> T recording(java.util.List<String> into, java.util.function.Supplier<T> f) {
        REC.set(into);
        try {
            return f.get();
        } finally {
            REC.remove();
        }
    }

    public static void rendered(String sql) {
        java.util.List<String> into = REC.get();
        if (into != null) {
            into.add(sql);
        }
    }

    /** {@code f} run with the new road switched off on this thread. */
    public static <T> T oldRoad(java.util.function.Supplier<T> f) {
        OLD.set(Boolean.TRUE);
        try {
            return f.get();
        } finally {
            OLD.remove();
        }
    }

    public static boolean oldRoadNow() {
        return OLD.get() != null;
    }

    /** The statements of one plan by each road, paired in the order they were rendered. */
    public static void pairTexts(java.util.List<String> primary, java.util.List<String> shadow) {
        if (primary.size() != shadow.size()) {
            log("unpaired\t" + primary.size() + " " + shadow.size());
            return;
        }
        for (int i = 0; i < primary.size(); i++) {
            if (TEXTS.put(primary.get(i), shadow.get(i)) == null) {
                log(primary.get(i).equals(shadow.get(i)) ? "planned-same-text" : "planned-other-text");
            }
        }
    }

    public static @Nullable String textOf(String primary) {
        return TEXTS.get(primary);
    }

    public static String esc(@Nullable String s) {
        return String.valueOf(s).replace("\\", "\\\\").replace("\n", "\\n").replace("\t", " ");
    }

    public static synchronized void log(String line) {
        if (DIR == null) {
            return;
        }
        try {
            Files.writeString(Path.of(DIR, ProcessHandle.current().pid() + ".tsv"), line + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
