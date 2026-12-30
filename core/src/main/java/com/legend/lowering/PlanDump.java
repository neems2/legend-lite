package com.legend.lowering;

import com.legend.compiler.spec.typed.TypedSpec;

/** A temporary probe: a typed tree's shape, node kinds only. */
final class PlanDump {
    private PlanDump() {
    }

    static String of(TypedSpec s) {
        StringBuilder b = new StringBuilder();
        walk(s, b, 0);
        return b.toString();
    }

    private static void walk(TypedSpec s, StringBuilder b, int depth) {
        if (depth > 6) {
            b.append("..");
            return;
        }
        String n = s.getClass().getSimpleName().replace("Typed", "");
        b.append(n);
        if (s instanceof com.legend.compiler.spec.typed.TypedNativeCall c) {
            b.append(':').append(c.function());
        }
        if (s instanceof com.legend.compiler.spec.typed.TypedJoin j) {
            b.append(':').append(j.kind().value()).append(j.prefix().map(p -> "/" + p).orElse("")).append(j.userCondition() ? "/user" : "");
        }
        if (s instanceof com.legend.compiler.spec.typed.TypedFilter f) {
            b.append(':').append(f.stamp());
        }
        if (s instanceof com.legend.compiler.spec.typed.TypedPropertyAccess p) {
            b.append(':').append(p.property());
        }
        if (s instanceof com.legend.compiler.spec.typed.TypedVariable v) {
            b.append(':').append(v.name());
        }
        if (s instanceof com.legend.compiler.spec.typed.TypedTableReference t) {
            b.append(':').append(t.table());
        }
        var kids = s.children();
        if (!kids.isEmpty()) {
            b.append('(');
            for (int i = 0; i < kids.size(); i++) {
                if (i > 0) {
                    b.append(", ");
                }
                walk(kids.get(i), b, depth + 1);
            }
            b.append(')');
        }
    }
}
