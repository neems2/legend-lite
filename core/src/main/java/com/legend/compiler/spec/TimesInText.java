// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

import com.legend.base.Nullable;
import com.legend.builtin.Pure;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.PlatformTypes;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.FreeVars;
import com.legend.compiler.spec.typed.TypedCTime;
import com.legend.compiler.spec.typed.TypedCast;
import com.legend.compiler.spec.typed.TypedCollection;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.compiler.spec.typed.TypedTypeRef;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.model.FunctionId;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A STATEMENT'S TIMES HELD IN TEXT: a StrictTime property mapped to a column of text, which legend-engine's edition
 * leaves as the text ({@code typeAsDeclared} alone; the other editions cast it where it is typed). A statement with no
 * time of its own answers the text as written, as legend-engine does. One that holds a time -- a literal, a parameter, a
 * value computed ({@link #holdsATime}) -- legend-engine cannot run at all, so there the property is read as the time it
 * is, at every read. The choice is the statement's, never a comparison's: text and a time never meet in one, nor text and
 * a time that is not there.
 */
public final class TimesInText {

    private TimesInText() {
    }

    /** {@code resolved}, a statement's body once its store is resolved, with its times in text read as it reads them. */
    public static List<TypedSpec> settled(List<TypedSpec> resolved) {
        TypedNativeCall text = null;
        for (TypedSpec statement : resolved) {
            text = text != null ? text : firstInText(statement);
        }
        if (text == null) {
            return resolved;
        }
        TypedNativeCall held = text;
        java.util.function.UnaryOperator<TypedSpec> read = holdsATime(resolved)
                ? n -> inText(n) ? asTheTime((TypedNativeCall) n) : n
                : n -> notThere(n) ? noText(held, n.info()) : n;
        List<TypedSpec> settled = new ArrayList<>(resolved);
        settled.replaceAll(s -> s.rewriteNodes(n -> true, read));
        return settled;
    }

    private static @Nullable TypedNativeCall firstInText(TypedSpec statement) {
        TypedNativeCall[] found = new TypedNativeCall[1];
        return statement.anyNode(n -> {
            if (inText(n)) {
                found[0] = (TypedNativeCall) n;
            }
            return found[0] != null;
        }) ? found[0] : null;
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

    /** Whether {@code n} is a StrictTime that is not there: a member of a union that does not map the property, an empty
     *  list cast to one. */
    private static boolean notThere(TypedSpec n) {
        return n.info().type() == Type.Primitive.STRICT_TIME && (n instanceof TypedCollection c && c.elements().isEmpty()
                || n instanceof TypedCast cast && PlatformTypes.isNil(cast.source().info().type()));
    }

    /** The text that is not there, held as {@code held} holds one. */
    private static TypedSpec noText(TypedNativeCall held, ExprType info) {
        List<TypedSpec> args = new ArrayList<>(held.args());
        args.set(0, new TypedCollection(List.of(), new ExprType(Type.Primitive.STRING, info.multiplicity())));
        return held.with(args, info, held.pos());
    }

    /** Whether {@code body} holds a time: a value in it makes one, is one given to it, or is read out of a table with a
     *  column of the database's own time type (legend-engine has no such type, so it compiles no such store). What a type
     *  mentions says nothing: a window, a column's name and a value that is not there are of a type that does. */
    private static boolean holdsATime(List<TypedSpec> body) {
        Set<String> given = FreeVars.ofBody(body);
        return body.stream().anyMatch(s -> s.anyNode(n -> n instanceof TypedTableReference table
                ? Type.schemaView(table.info().type()) instanceof Type.RelationType row
                        && row.columns().stream().anyMatch(c -> c.type() == Type.Primitive.STRICT_TIME)
                : n.info().type() == Type.Primitive.STRICT_TIME && makesATime(n, given)));
    }

    private static boolean makesATime(TypedSpec n, Set<String> given) {
        return switch (n) {
            case TypedCTime ignored -> true;
            case TypedVariable v -> given.contains(v.name());
            case TypedCast cast -> cast.source().info().type() != Type.Primitive.STRICT_TIME && !notThere(n);
            // (a function that answers a time whatever it is given, and one told to: to(@StrictTime))
            case TypedNativeCall call -> !inText(n) && (call.callee().returnType() == Type.Primitive.STRICT_TIME
                    || call.args().stream().anyMatch(TypedTypeRef.class::isInstance));
            default -> false;
        };
    }
}
