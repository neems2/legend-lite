import re
exec(open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/leaf1.py').read().split("s=open('RelOpTranslator.java')")[0])
edit('SemiStructuredArrays.java',[
('''    /** Translates an operation that is one value, with {@code scope} as what its names mean. */
    interface Values {
        SetNode of(RelationalOperation op);
    }

''',''),
('''    private final Values values;

    SemiStructuredArrays(Values values) {
        this.values = values;
    }

    /** What {@code $name} means in {@code scope}, or null outside a lambda that takes it. */
    static @com.legend.base.Nullable SetNode parameter(String name) {
        return scope.get(PARAMETER + name);
    }
''','''    private final BodyBuilder b;
    /** Translates an operation that is one value. */
    private final RelOpTranslator values;

    SemiStructuredArrays(BodyBuilder b, RelOpTranslator values) {
        this.b = b;
        this.values = values;
    }
'''),
('    /** Before a lambda parameter\'s name in the scope the translator carries, where no table\'s name has it. */\n    private static','    /** Before a lambda parameter\'s name among the tables the translator has in reach, where no table\'s name has it. */\n    static'),
('SetNodes.form(CoreFn.TO_MANY, List.of(document(call), named(type)))','b.toMany(document(call), type)'),
('''            return new Elements(SetNodes.form(CoreFn.FILTER, List.of(from.collection(),
                    lambda(keep, scope, inside -> values.of(keep.body(), inside)))), from.type());
''','''            return new Elements(b.filter(from.collection(), elementOf(keep),
                    element -> inside(keep, element).values.translate(keep.body())), from.type());
'''),
('''            return new Elements(map(transformed(array(call.args().get(0))),
                    lambda(each, scope, inside -> values.of(each.body(), inside))), extractedType(each.body()));
''','''            return new Elements(b.map(transformed(array(call.args().get(0))).collection(), elementOf(each),
                    element -> inside(each, element).values.translate(each.body())), extractedType(each.body()));
'''),
('''                return new Elements(map(transformed(array(inner.args().get(0))),
                        lambda(each, scope, inside -> array(yielded, inside).collection())), elementType(yielded));
''','''                return new Elements(b.map(transformed(array(inner.args().get(0))).collection(), elementOf(each),
                        element -> inside(each, element).array(yielded).collection()), elementType(yielded));
'''),
('    private static Elements same(DynaFn fn, Elements of) {','    private Elements same(DynaFn fn, Elements of) {'),
('    private static SetNode pure(DynaFn fn, SetNode... args) {','    private SetNode pure(DynaFn fn, SetNode... args) {'),
('''    private static SetNode map(Elements from, SetNode.Lambda each) {
        return SetNodes.form(CoreFn.MAP, List.of(from.collection(), each));
    }

''',''),
('    private static SetNode texts(Elements read) {','    private SetNode texts(Elements read) {'),
('''        SetNode.Row element = new SetNode.Row("array_element");
        return map(read, new SetNode.Lambda(List.of(element),
                List.of(SetNodes.form(CoreFn.CAST, List.of(element, named("String"))))));
''','''        return b.map(read.collection(), "array_element", element -> b.cast(element, "String"));
'''),
('b.one(values.of(op))','b.one(values.translate(op))'),
('SemiStructuredPath.read(values.of(call.args().get(0)), steps)','SemiStructuredPath.read(b, values.translate(call.args().get(0)), steps)'),
('''    private static SetNode.Lambda lambda(RelationalOperation.Lambda written, Map<String, SetNode> scope,
            java.util.function.Function<Map<String, SetNode>, SetNode> body) {
        String name = written.parameters().get(0);
        // (its own name in Pure: a row's variable may have the name the store's author chose)
        SetNode.Row element = new SetNode.Row("array_" + name);
        Map<String, SetNode> inside = new HashMap<>();
        inside.put(PARAMETER + name, element);
        return new SetNode.Lambda(List.of(element), List.of(body.apply(inside)));
    }
''','''    /** The name the one parameter of {@code lambda} is written under: its own, as a row's variable may have the name the
     *  store's author chose. */
    private static String elementOf(RelationalOperation.Lambda lambda) {
        return "array_" + lambda.parameters().get(0);
    }

    /** This, in the body of {@code lambda}, whose one parameter is {@code element}. */
    private SemiStructuredArrays inside(RelationalOperation.Lambda lambda, SetNode element) {
        return new SemiStructuredArrays(b, values.with(PARAMETER + lambda.parameters().get(0), element));
    }
'''),
('''    private static SetNode.TypeOf named(String type) {
        return SetNodes.type(type);
    }

''',''),
('import com.legend.compiler.spec.SetNodes;\n','import com.legend.compiler.spec.BodyBuilder;\n'),
('import com.legend.platform.CoreFn;\n',''),
('import java.util.HashMap;\n',''),
])
