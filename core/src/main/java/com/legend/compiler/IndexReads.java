// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler;

import java.util.HashSet;
import java.util.Set;

/**
 * SPIKE (the edit-time delta of the body check, its fast path): which elements of the model's text an answer was made
 * from, noted at the index, the lowest lookup layer. A read names the element it read ({@link #element}); a read that
 * may depend on any element of a kind, or on anything, says so ({@link #whole}: {@code "K:Class"}, {@code "*"}). An
 * answer kept in a cache hands its reads to whoever finds it there ({@link #replay}). One thread, as a compile is.
 */
public final class IndexReads {

    /** What was read while one answer was made. */
    public static final class Frame {
        public final Set<String> names = new HashSet<>();
        public final Set<String> whole = new HashSet<>();
        private Frame outer;

        public void add(Frame other) {
            names.addAll(other.names);
            whole.addAll(other.whole);
        }
    }

    private IndexReads() {
    }

    /** Whether reads are noted at all: off, every call here does nothing. */
    public static boolean on;
    private static Frame top;

    public static void element(String name) {
        if (top != null && name != null) {
            top.names.add(name);
        }
    }

    public static void whole(String what) {
        if (top != null) {
            top.whole.add(what);
        }
    }

    /** A function's name read: the function's element, or what lifted it (a class's member, a mapping's expansion). */
    public static void function(String name, ModelBuilder index) {
        if (top == null) {
            return;
        }
        int sigil = name.indexOf('$');
        if (sigil < 0) {
            top.names.add(name);
            return;
        }
        String owner = name.substring(0, sigil);
        if (index.expandsOnDemand(owner)) {
            replay(index.expansionReads(owner));
        } else if (index.hasElement(owner)) {
            top.names.add(owner);
        } else {
            top.whole.add("*");
        }
    }

    public static Frame push() {
        if (!on) {
            return null;
        }
        Frame f = new Frame();
        f.outer = top;
        top = f;
        return f;
    }

    /** End {@code f}: what it read is also the read of the answer being made around it. */
    public static Frame pop(Frame f) {
        if (f == null) {
            return null;
        }
        if (top != f) {
            throw new IllegalStateException("index reads out of order");
        }
        top = f.outer;
        if (top != null) {
            top.add(f);
        }
        return f;
    }

    /** An answer found in a cache: its reads are the finder's. One kept with no reads noted may have read anything. */
    public static void replay(Frame kept) {
        if (top == null) {
            return;
        }
        if (kept == null) {
            top.whole.add("*");
        } else {
            top.add(kept);
        }
    }
}
