// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.delta;

import com.legend.compiler.element.ModelContext;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * SPIKE (the edit-time delta of the body check): one check's record of what each unit of the check read of the model.
 * The type-checker is handed {@link #context()}, a view of the model that answers as the model does and notes, for the
 * unit being checked, every question asked and its answer. A unit's earlier result stands again when the unit itself
 * and every answer it got are the same in the new model ({@link #stands}); the answers are compared by {@link Fp}.
 * A unit that read something this cannot follow (the raw index, an argument that is no name, an answer that raised)
 * is never reused.
 */
public final class Reads {

    /** One question asked of the model, and the fingerprint of its answer in the check that asked it. */
    public static final class Token {
        final String key;
        final String question;
        final java.util.function.Function<ModelContext, Object> again;
        Object answer;
        boolean answered;
        long fp;
        boolean unusable;
        /** The elements this answer was made from, noted at the index (the fast path). */
        com.legend.compiler.IndexReads.Frame from;

        Token(String key, String question, java.util.function.Function<ModelContext, Object> again) {
            this.key = key;
            this.question = question;
            this.again = again;
        }
    }

    /** What one unit read while it was checked. */
    public static final class Frame {
        final java.util.LinkedHashSet<Token> tokens = new java.util.LinkedHashSet<>();
        final Map<Class<?>, Object> derived = new HashMap<>();
        boolean poisoned;
        String poison;
        final Frame outer;

        Frame(Frame outer) {
            this.outer = outer;
        }

        public void absorbFrom(Frame other) {
            tokens.addAll(other.tokens);
            if (other.poisoned && !poisoned) {
                poisoned = true;
                poison = other.poison;
            }
        }
    }

    /** A unit's result kept between checks: clean, with what it read. */
    public record Kept(long own, Token[] tokens, Object result, java.util.Set<String> names,
            java.util.Set<String> whole) {
    }

    /** What an edit changed, by the text of each element (the fast path's measure of sameness). */
    public static final class Edit {
        /** Whether the elements are the same ones in the same order: no name appeared, went or moved. */
        public boolean sameNames;
        public final java.util.Set<String> changedNames = new java.util.HashSet<>();
        public final java.util.Set<String> changedKinds = new java.util.HashSet<>();
    }

    /** What is held between two checks. */
    public static final class State {
        public final Map<String, Kept> units = new HashMap<>();
        /** Each element's key, name, kind and the hash of its text and imports, in the text's order. */
        public java.util.List<String[]> elements = List.of();
        public long[] elementHashes = new long[0];
        public long global;
        public int tokens;
    }

    /** -Ddelta.trust=true: a measurement, never a check: every kept result stands unasked. */
    public static final boolean TRUST = Boolean.getBoolean("delta.trust");

    private final ModelContext target;
    private final ModelContext proxy;
    private final Fp fp = new Fp();
    private final Map<String, Token> tokens = new HashMap<>();
    private final Map<String, Boolean> same = new HashMap<>();
    private final State before;
    private final State after = new State();
    private Frame frame;
    private int depth;
    private boolean allStale;

    // counters, for the report
    public int unitsSeen;
    public int unitsReused;
    public int unitsChecked;
    public int unitsNotKept;
    public int tokensRevalidated;
    public long validateNanos;
    public long fingerprintNanos;
    public final Map<String, Integer> poisons = new java.util.TreeMap<>();
    public final Map<String, Integer> staleBy = new java.util.TreeMap<>();
    public boolean explain;
    public int unitsFast;
    public int crossChecked;
    public final List<String> crossViolations = new ArrayList<>();
    public final Map<String, Integer> slowBecause = new java.util.TreeMap<>();
    /** -Ddelta.fast=false: no fast path. -Ddelta.cross=true: each unit the fast path lets stand is asked the slow
     *  way too, and a disagreement is a violation. */
    public static final boolean FAST = !"false".equals(System.getProperty("delta.fast"));
    public static final boolean CROSS = Boolean.getBoolean("delta.cross");
    private Edit edit;

    public void edit(Edit edit) {
        this.edit = edit;
    }
    /** By question: how many were asked again, and the nanoseconds it took (asking and fingerprinting). */
    public final Map<String, long[]> askedAgain = new java.util.TreeMap<>();
    public final Map<String, Long> sections = new java.util.LinkedHashMap<>();

    public Reads(ModelContext target, State before) {
        this.target = target;
        this.before = before;
        this.proxy = (ModelContext) java.lang.reflect.Proxy.newProxyInstance(ModelContext.class.getClassLoader(),
                new Class<?>[] {ModelContext.class}, this::invoke);
    }

    /** The model as the type-checker reads it: every answer noted for the unit being checked. */
    public ModelContext context() {
        return proxy;
    }

    public ModelContext model() {
        return target;
    }

    public State after() {
        after.tokens = tokens.size();
        return after;
    }

    public Fp fingerprints() {
        return fp;
    }

    /** A fact the whole check depends on outside the model's answers: when it differs, nothing is reused. */
    public void global(long value) {
        after.global = after.global * 31 + value;
    }

    public void globalsDone() {
        allStale = before == null || before.global != after.global;
    }

    // ---- frames -------------------------------------------------------------------------------------------------

    public Frame push() {
        frame = new Frame(frame);
        return frame;
    }

    /** End {@code f}; what it read is its outer frame's too. */
    public Frame pop(Frame f) {
        if (frame != f) {
            throw new IllegalStateException("frames out of order");
        }
        frame = f.outer;
        if (frame != null) {
            absorb(f);
        }
        return f;
    }

    /** The unit being checked also depends on what {@code inner} read (an answer kept from an earlier unit). */
    public void absorb(Frame inner) {
        if (frame == null || inner == null) {
            return;
        }
        frame.tokens.addAll(inner.tokens);
        if (inner.poisoned) {
            poison(inner.poison);
        }
    }

    public boolean inFrame() {
        return frame != null;
    }

    public void poison(String why) {
        if (frame != null && !frame.poisoned) {
            frame.poisoned = true;
            frame.poison = why;
        }
    }

    // ---- the view -----------------------------------------------------------------------------------------------

    private Object invoke(Object self, Method method, Object[] args) throws Throwable {
        String name = method.getName();
        if (method.getDeclaringClass() == Object.class) {
            return switch (name) {
                case "equals" -> self == args[0];
                case "hashCode" -> System.identityHashCode(self);
                default -> "Reads.view(" + target + ")";
            };
        }
        if (frame == null || depth > 0) {
            return call(method, args);
        }
        if (name.equals("derived")) {
            // a derived fact is a memo over the model: a unit computes its own, so what it reads of it is noted
            Object hit = frame.derived.get(args[0]);
            if (hit == null) {
                @SuppressWarnings("unchecked")
                java.util.function.Function<ModelContext, Object> derive =
                        (java.util.function.Function<ModelContext, Object>) args[1];
                hit = derive.apply(proxy);
                frame.derived.put((Class<?>) args[0], hit);
            }
            return hit;
        }
        if (name.equals("implementations")) {
            if (implementations == null) {
                implementations = com.legend.platform.ImplementationTable.noted(target.implementations(), watch);
            }
            return implementations;
        }
        if (name.equals("declarations")) {
            if (declarations == null) {
                declarations = com.legend.platform.DeclarationTable.noted(target.declarations(), watch);
            }
            return declarations;
        }
        if (name.equals("index") || name.equals("withConnectionData")) {
            poison(name);
            return call(method, args);
        }
        StringBuilder key = new StringBuilder(name);
        if (args != null) {
            for (Object a : args) {
                if (a == null) {
                    key.append("|\u0000");
                } else if (a instanceof String || a instanceof Boolean || a instanceof Number) {
                    key.append('|').append(a);
                } else {
                    poison("argument " + a.getClass().getSimpleName() + " of " + name);
                    return call(method, args);
                }
            }
        }
        key.append('#').append(method.getParameterCount());
        String k = key.toString();
        Token t = tokens.get(k);
        if (t == null) {
            t = new Token(k, name, ctx -> {
                try {
                    return method.invoke(ctx, args);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
            tokens.put(k, t);
        }
        frame.tokens.add(t);
        Object answer;
        depth++;
        com.legend.compiler.IndexReads.Frame from = com.legend.compiler.IndexReads.push();
        try {
            answer = call(method, args);
        } catch (Throwable raised) {
            t.unusable = true;
            poison("raised in " + name);
            throw raised;
        } finally {
            depth--;
            com.legend.compiler.IndexReads.pop(from);
            if (from != null) {
                if (t.from == null) {
                    t.from = from;
                } else {
                    t.from.add(from);
                }
            }
        }
        if (answer instanceof java.util.stream.Stream<?> s) {
            List<?> all = s.toList();
            note(t, all);
            return all.stream();
        }
        note(t, answer);
        return answer;
    }

    private com.legend.platform.ImplementationTable implementations;
    private com.legend.platform.DeclarationTable declarations;

    /** The function tables' questions, each a read of the unit being checked. */
    private final com.legend.platform.ImplementationTable.Watch watch = new com.legend.platform.ImplementationTable.Watch() {
        @Override
        public void asked(String question, Object about, Object answer) {
            if (frame == null || depth > 0) {
                return;
            }
            String k = question + "|" + about;
            Token t = tokens.get(k);
            if (t == null) {
                t = new Token(k, question, switch (question) {
                    case "implementations.of" -> ctx -> ctx.implementations().of((com.legend.model.FunctionId) about);
                    case "declarations.get" -> ctx -> ctx.declarations().get((com.legend.model.FunctionId) about);
                    case "declarations.at" -> ctx -> ctx.declarations().at((String) about);
                    default -> throw new IllegalStateException(question);
                });
                tokens.put(k, t);
            }
            frame.tokens.add(t);
            note(t, answer);
            if (t.from == null && com.legend.compiler.IndexReads.on) {
                // a table keeps its rows: the answer is of the declarations at this id or name, whoever asked first
                com.legend.compiler.IndexReads.Frame from = com.legend.compiler.IndexReads.push();
                try {
                    com.legend.compiler.ModelBuilder index = target.index().orElseThrow();
                    if (about instanceof com.legend.model.FunctionId id) {
                        com.legend.model.Function declared = target.declarations().get(id);
                        if (declared != null) {
                            com.legend.compiler.IndexReads.function(declared.qualifiedName(), index);
                        }
                    } else {
                        com.legend.compiler.IndexReads.function((String) about, index);
                    }
                } finally {
                    com.legend.compiler.IndexReads.pop(from);
                }
                t.from = from;
            }
        }

        @Override
        public void whole(String question) {
            poison(question);
        }
    };

    private void note(Token t, Object answer) {
        if (!t.answered) {
            t.answered = true;
            t.answer = answer;
        }
    }

    private Object call(Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    // ---- units --------------------------------------------------------------------------------------------------

    /** The fingerprint of {@code o}, or {@link Fp#OPAQUE} when part of it cannot be read. */
    public long fingerprint(Object o) {
        long t0 = System.nanoTime();
        try {
            long was = fp.opaqueCount;
            long h = fp.of(o);
            return fp.opaqueCount != was ? Fp.OPAQUE : h;
        } finally {
            fingerprintNanos += System.nanoTime() - t0;
        }
    }

    /** The result kept for unit {@code key} when it stands for the new model, else null: the unit is checked. */
    public Object stands(String key, java.util.function.LongSupplier ownOf, long[] ownOut) {
        unitsSeen++;
        Kept fastKept = allStale || TRUST || !FAST || edit == null ? null : before.units.get(key);
        if (fastKept != null && fastKept.names != null) {
            String slow = slowReason(fastKept);
            if (slow == null) {
                unitsFast++;
                if (CROSS) {
                    crossChecked++;
                    long own = ownOf.getAsLong();
                    String stale = own != fastKept.own ? "the unit itself" : null;
                    for (int i = 0; stale == null && i < fastKept.tokens.length; i++) {
                        if (!same(fastKept.tokens[i])) {
                            stale = fastKept.tokens[i].key;
                        }
                    }
                    if (stale != null) {
                        crossViolations.add(key + " <- " + stale);
                        ownOut[0] = own;
                        staleBy.merge("cross-check", 1, Integer::sum);
                        return null;
                    }
                }
                unitsReused++;
                after.units.put(key, fastKept);
                return fastKept.result;
            }
            slowBecause.merge(slow, 1, Integer::sum);
        }
        long own = TRUST ? 1 : ownOf.getAsLong();
        ownOut[0] = own;
        Kept kept = allStale ? null : before.units.get(key);
        if (kept == null) {
            stale(before == null ? "first check" : allStale ? "a global fact" : "no result kept");
            return null;
        }
        if (TRUST) {
            // a measurement only: the floor of a delta whose every check of sameness is free
            unitsReused++;
            after.units.put(key, kept);
            return kept.result;
        }
        if (own == Fp.OPAQUE || kept.own != own) {
            stale("the unit itself");
            return null;
        }
        long t0 = System.nanoTime();
        try {
            for (Token old : kept.tokens) {
                if (!same(old)) {
                    stale(explain ? old.key : old.question);
                    return null;
                }
            }
        } finally {
            validateNanos += System.nanoTime() - t0;
        }
        unitsReused++;
        after.units.put(key, kept);
        return kept.result;
    }

    /** Why {@code kept} cannot stand by the elements' texts alone, or null when it can. */
    private String slowReason(Kept kept) {
        if (!edit.sameNames) {
            return "a name appeared, went or moved";
        }
        if (edit.changedNames.isEmpty()) {
            return null;
        }
        if (kept.whole.contains("*")) {
            return "read something unattributed";
        }
        for (String kind : edit.changedKinds) {
            if (kept.whole.contains(kind)) {
                return "read every " + kind.substring(2);
            }
        }
        for (String name : edit.changedNames) {
            if (kept.names.contains(name)) {
                return "read a changed element";
            }
        }
        return null;
    }

    private void stale(String why) {
        staleBy.merge(why, 1, Integer::sum);
    }

    private boolean same(Token old) {
        Boolean known = same.get(old.key);
        if (known != null) {
            return known;
        }
        tokensRevalidated++;
        boolean ok;
        long t0 = System.nanoTime();
        try {
            Object now = old.again.apply(target);
            if (now instanceof java.util.stream.Stream<?> s) {
                now = s.toList();
            }
            long h = fingerprint(now);
            ok = h != Fp.OPAQUE && h == old.fp;
        } catch (RuntimeException raised) {
            ok = false;
        }
        long[] cost = askedAgain.computeIfAbsent(old.question, q -> new long[2]);
        cost[0]++;
        cost[1] += System.nanoTime() - t0;
        same.put(old.key, ok);
        return ok;
    }

    /** Keep unit {@code key}'s clean result with what {@code f} read; a unit that read what this cannot follow is
     *  not kept. */
    public void keep(String key, long own, Frame f, Object result, com.legend.compiler.IndexReads.Frame ownFrom) {
        unitsChecked++;
        if (f.poisoned || own == Fp.OPAQUE) {
            unitsNotKept++;
            poisons.merge(f.poisoned ? String.valueOf(f.poison) : "the unit itself is opaque", 1, Integer::sum);
            return;
        }
        java.util.Set<String> names = null;
        java.util.Set<String> whole = null;
        if (ownFrom != null) {
            names = new java.util.HashSet<>(ownFrom.names);
            whole = new java.util.HashSet<>(ownFrom.whole);
            for (Token t : f.tokens) {
                if (t.from == null) {
                    whole.add("*");
                } else {
                    names.addAll(t.from.names);
                    whole.addAll(t.from.whole);
                }
            }
        }
        after.units.put(key, new Kept(own, f.tokens.toArray(new Token[0]), result, names, whole));
    }

    /** The check is over: every answer noted in it is fingerprinted and let go. */
    public void finish() {
        List<String> dropped = new ArrayList<>();
        IdentityHashMap<Token, Boolean> bad = new IdentityHashMap<>();
        for (Token t : tokens.values()) {
            if (t.unusable || !t.answered) {
                bad.put(t, Boolean.TRUE);
                continue;
            }
            t.fp = fingerprint(t.answer);
            t.answer = null;
            if (t.fp == Fp.OPAQUE) {
                bad.put(t, Boolean.TRUE);
                poisons.merge("opaque answer of " + t.question, 1, Integer::sum);
            }
        }
        if (!bad.isEmpty()) {
            for (Map.Entry<String, Kept> e : after.units.entrySet()) {
                for (Token t : e.getValue().tokens) {
                    if (bad.containsKey(t)) {
                        dropped.add(e.getKey());
                        break;
                    }
                }
            }
            dropped.forEach(after.units::remove);
            unitsNotKept += dropped.size();
        }
    }
}
