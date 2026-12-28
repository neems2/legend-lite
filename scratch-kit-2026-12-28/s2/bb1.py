p='core/src/main/java/com/legend/compiler/spec/BodyBuilder.java'
s=open(p,encoding='utf-8').read()
def r(a,b,n=1):
    global s
    assert s.count(a)==n,(s.count(a),a[:90])
    s=s.replace(a,b)
r("""        return PRIMITIVES.contains(simple) ? simple : null;
    }
@@
}""","""        return PRIMITIVES.contains(simple) ? simple : null;
    }

    /** Whether {@code value} reads a document's field with no type stated. */
    private static boolean untyped(SetNode value) {
        String function = value instanceof SetNode.Call call ? call.function()
                : value instanceof SetNode.Pure pure && pure.written() instanceof AppliedFunction written
                        ? written.function() : null;
        return NativeFn.RowGetter.GET.property().equals(function);
    }

    /** Whether {@code value} is a link or an instance, which a property that takes exactly one takes as it is. */
    private static boolean takenAsItIs(SetNode value) {
        return value instanceof SetNode.Call call ? takenAsItIs(call.function(), call.referents())
                : value instanceof SetNode.Pure pure && pure.written() instanceof AppliedFunction written
                        && takenAsItIs(written.function(), written.referents());
    }

    private static boolean takenAsItIs(String function, List<String> referents) {
        return ResolvedNames.form(function, referents).orElse(null) == CoreFn.NAVIGATE
                || function.equals(Pure.Lite.LEGACY_NAVIGATE)
                || function.equals(Pure.Lite.OTHERWISE)
                || function.equals(AppliedFunction.NEW);
    }

    // =====================================================================
    //  Parts of a call
    // =====================================================================

    private static SetNode.Lambda ofNone(SetNode value) {
        return new SetNode.Lambda(List.of(), List.of(value));
    }

    private static SetNode.Lambda ofOne(String row, UnaryOperator<SetNode> value) {
        SetNode.Row of = new SetNode.Row(row);
        return new SetNode.Lambda(List.of(of), List.of(value.apply(of)));
    }

    private static SetNode.Lambda ofTwo(String first, String second, BinaryOperator<SetNode> value) {
        SetNode.Row left = new SetNode.Row(first);
        SetNode.Row right = new SetNode.Row(second);
        return new SetNode.Lambda(List.of(left, right), List.of(value.apply(left, right)));
    }

    /** {@code name} as no person can write it. */
    private static String own(String name) {
        return SetNode.Row.own(name).name();
    }

    private static SetNode.TypeOf type(String name) {
        return new SetNode.TypeOf(NameResolver.builtTypeName(name));
    }

    private static SetNode.Cols columns(String row, Function<SetNode, List<Column>> columns) {
        SetNode.Row of = new SetNode.Row(row);
        return columns(of, columns.apply(of));
    }

    private static SetNode.Cols columns(SetNode.Row row, List<Column> columns) {
        List<SetNode.Col> cols = new ArrayList<>(columns.size());
        for (Column column : columns) {
            cols.add(new SetNode.Col(column.name(), new SetNode.Lambda(List.of(row), List.of(column.value())), null));
        }
        return new SetNode.Cols(cols);
    }

    private static SetNode.Cols aggregates(SetNode.Row row, List<Aggregate> aggregates) {
        List<SetNode.Col> cols = new ArrayList<>(aggregates.size());
        for (Aggregate aggregate : aggregates) {
            cols.add(new SetNode.Col(aggregate.name(), new SetNode.Lambda(List.of(row), List.of(aggregate.of())),
                    ofOne("vals", aggregate.reduced())));
        }
        return new SetNode.Cols(cols);
    }

    private static SetNode.Cols named(List<String> columns) {
        List<SetNode.Col> cols = new ArrayList<>(columns.size());
        for (String column : columns) {
            cols.add(new SetNode.Col(column, null, null));
        }
        return new SetNode.Cols(cols);
    }

    private static SetNode.Col slot(String name, SetNode rows, @Nullable String frame) {
        return new SetNode.Col(name, ofNone(rows), null, frame);
    }
}""")
r("import com.legend.compiler.NameResolver;\n","import com.legend.compiler.NameResolver;\nimport com.legend.compiler.ResolvedNames;\n")
r("import java.util.ArrayList;\nimport java.util.LinkedHashMap;\nimport java.util.List;\nimport java.util.Map;\nimport java.util.Objects;\n","import java.util.ArrayList;\nimport java.util.Collection;\nimport java.util.List;\nimport java.util.Map;\n")
r("import com.legend.model.FunctionBody;\nimport com.legend.model.NodeBody;\n","")
open(p,'w',encoding='utf-8').write(s)
