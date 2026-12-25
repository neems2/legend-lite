// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.model;

/** PROBE, never merged: every place a set's node is typed through its written Pure, or product code reads a set's
 *  written Pure, printed as the JVM ends, which then fails. */
public final class FallbackProbe {
    private static final java.util.Map<String, String> HITS = new java.util.concurrent.ConcurrentHashMap<>();

    private static volatile boolean hooked;

    /** The JVM's end hook, loaded by a name the browser's compiler does not follow. */
    private static void hook() {
        if (hooked) {
            return;
        }
        hooked = true;
        try {
            Class.forName(String.join(".", "com", "legend", "model", "FallbackProbeHook"));
        } catch (ClassNotFoundException | LinkageError none) {
            System.err.println("FALLBACK-PROBE no hook here");
        }
    }

    public static java.util.Map<String, String> hits() {
        return HITS;
    }

    private FallbackProbe() {
    }

    public static void hit(String kind, java.util.function.Supplier<String> detail) {
        hook();
        HITS.computeIfAbsent(kind, k -> {
            String d = detail.get().replaceAll("referents=\\[[^\\]]*\\], infix=false", "")
                    .replaceAll("SourceInfo\\[[^\\]]*\\]", "@").replaceAll(", function2=null, alias=null", "");
            return d.substring(0, Math.min(d.length(), 1200));
        });
    }

    public static String kind(SetNode node) {
        return node.getClass().getSimpleName()
                + (node instanceof SetNode.Call c ? " " + c.function() + "/" + c.parameters().size() : "");
    }

    /** A read of a set's written Pure: counted unless a test reads it itself. */
    public static void written() {
        StackTraceElement[] stack = new Throwable().getStackTrace();
        java.util.List<String> near = new java.util.ArrayList<>();
        for (StackTraceElement e : stack) {
            String c = e.getClassName();
            if (c.startsWith("java.") || c.equals("com.legend.model.SetBody") || c.equals("com.legend.model.NodeBody")
                    || c.equals(FallbackProbe.class.getName())) {
                continue;
            }
            near.add(c.substring(c.lastIndexOf('.') + 1) + "#" + e.getMethodName());
            if (near.size() == 5) {
                break;
            }
        }
        for (String frame : near.subList(0, Math.min(3, near.size()))) {
            if (frame.contains("Test") || frame.contains("Typings") || frame.contains("Assert")) {
                return;
            }
        }
        hit("WRITTEN " + (near.isEmpty() ? "?" : near.get(0)) + " < " + (near.size() > 1 ? near.get(1) : "?"),
                () -> String.join(" < ", near));
    }
}
