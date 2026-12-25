// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.model;

/** PROBE, never merged: prints what {@link FallbackProbe} saw as the JVM ends, and fails a test's JVM. */
public final class FallbackProbeHook {
    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (FallbackProbe.hits().isEmpty()) {
                return;
            }
            FallbackProbe.hits().forEach((k, v) -> System.err.println("FALLBACK-PROBE " + k + " :: " + v));
            System.err.flush();
            // a build step reports and goes on, so that the tests after it run
            if (System.getenv("TEST_TARGET") != null) {
                Runtime.getRuntime().halt(97);
            }
        }));
    }

    private FallbackProbeHook() {
    }
}
