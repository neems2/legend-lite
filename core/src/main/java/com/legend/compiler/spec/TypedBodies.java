package com.legend.compiler.spec;

import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.TypedFunction;
import com.legend.compiler.spec.edition.Editions;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** SPIKE: the typed bodies of the model's own functions, kept with the model: a table for each edition, so one edition's
 *  typing never answers another. */
final class TypedBodies {

    record Table(Map<TypedFunction, CompiledFunction> bodies, Set<TypedFunction> refusing) {
        Table() {
            this(new IdentityHashMap<>(), Collections.newSetFromMap(new IdentityHashMap<>()));
        }
    }

    private final Map<Editions, Table> byEditions = new HashMap<>();

    static Table of(ModelContext ctx, Editions editions) {
        return Boolean.getBoolean("typedoff") ? new Table()
                : ctx.derived(TypedBodies.class, c -> new TypedBodies()).byEditions.computeIfAbsent(editions, e -> new Table());
    }
}
