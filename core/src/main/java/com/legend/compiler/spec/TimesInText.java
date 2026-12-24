// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

import com.legend.builtin.Pure;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.FreeVars;
import com.legend.compiler.spec.typed.TypedCast;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.model.FunctionId;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A STATEMENT'S TIMES HELD IN TEXT: a StrictTime property mapped to a column of text, which legend-engine's edition
 * leaves as the text ({@code typeAsDeclared} alone; the other editions cast it where it is typed). A statement with no
 * time of its own answers the text as written, as legend-engine does. One that holds a time -- a literal, a parameter, a
 * value computed -- legend-engine cannot run at all, so there the property is read as the time it is, at every read. The
 * choice is the statement's, never a comparison's: text and a time never meet in one.
 */
public final class TimesInText {

    private TimesInText() {
    }

    /** {@code resolved}, a statement's body once its store is resolved, with its times in text read as it reads them. */
    public static List<TypedSpec> settled(List<TypedSpec> resolved) {
        if (resolved.stream().noneMatch(s -> s.anyNode(n -> true, TimesInText::inText)) || !holdsATime(resolved)) {
            return resolved;
        }
        List<TypedSpec> read = new ArrayList<>(resolved);
        read.replaceAll(s -> s.rewriteNodes(n -> true, n -> inText(n) ? asTheTime((TypedNativeCall) n) : n));
        return read;
    }

    private static boolean inText(TypedSpec n) {
        return n instanceof TypedNativeCall c && Pure.TYPE_AS_DECLARED_ALONE.equals(c.callee().id())
                && c.info().type() == Type.Primitive.STRICT_TIME
                && c.args().get(0).info().type() == Type.Primitive.STRING;
    }

    private static TypedSpec asTheTime(TypedNativeCall text) {
        return new TypedCast(text.args().get(0), text.info().type(), text.info(),
                FunctionId.of(Pure.TYPE_AS_DECLARED__ANY_01));
    }

    private static boolean holdsATime(List<TypedSpec> body) {
        Set<String> free = FreeVars.ofBody(body);
        Map<TypedSpec, Boolean> times = new IdentityHashMap<>();
        for (TypedSpec s : body) {
            readsATime(s, times);
        }
        return times.keySet().stream().anyMatch(n -> !inText(n) && speaksOfATime(n.info().type())
                && n.children().stream().noneMatch(c -> Boolean.TRUE.equals(times.get(c)))
                && (!(n instanceof TypedVariable v) || free.contains(v.name()) && n.info().type() == Type.Primitive.STRICT_TIME));
    }

    /** Whether {@code n}, or a node beneath it, is of a type that speaks of a time: what a node above it takes its time
     *  from. */
    private static boolean readsATime(TypedSpec n, Map<TypedSpec, Boolean> known) {
        Boolean was = known.get(n);
        if (was != null) {
            return was;
        }
        boolean below = false;
        for (TypedSpec c : n.children()) {
            below |= readsATime(c, known);
        }
        boolean reads = below || speaksOfATime(n.info().type());
        known.put(n, reads);
        return reads;
    }

    private static boolean speaksOfATime(Type t) {
        return switch (t) {
            case Type.GenericType g -> g.arguments().stream().anyMatch(TimesInText::speaksOfATime);
            case Type.RelationType r -> r.columns().stream().anyMatch(c -> speaksOfATime(c.type()));
            default -> t == Type.Primitive.STRICT_TIME;
        };
    }
}
