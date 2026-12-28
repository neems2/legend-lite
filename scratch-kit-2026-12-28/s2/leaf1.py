import re
def edit(p, pairs, subs=()):
    s=open(p).read()
    for t in pairs:
        a,b,n=(t+(1,))[:3]
        c=s.count(a); assert c==n,(p,c,a[:100])
        s=s.replace(a,b)
    for a,b,n in subs:
        s,c=re.subn(a,b,s); assert c==n,(p,c,a)
    open(p,'w').write(s)
s=open('RelOpTranslator.java').read()
i=s.rindex('    /**',0,s.index('    static List<SetNode> variadicRun('))
j=s.index('    /** The declarations a dynafunction')
print(s[i:s.index('    static List<SetNode> variadicRun(')])
s=s[:i]+s[j:]
open('RelOpTranslator.java','w').write(s)
edit('RelOpTranslator.java',[
('    static List<String> dynaFnCandidates(','    private static List<String> dynaFnCandidates('),
('''    private static SetNode.Call functionCall(RelationalOperation.FunctionCall call, String name,
            List<SetNode> args, PipelineView pipeline) {
''','''    private SetNode functionCall(RelationalOperation.FunctionCall call, String name, List<SetNode> args) {
'''),
('''    private static SetNode.Call operatorCall(String fn, List<String> candidates, List<SetNode> args) {
        List<SetNode> shaped = variadicRun(fn, candidates, args);
        return shaped == args ? b.among(fn, candidates, args) : b.runAmong(fn, candidates, args);
    }
''','''    private SetNode operatorCall(String fn, List<String> candidates, List<SetNode> args) {
        return args.size() >= 2 && Pure.isVariadicRun(candidates) ? b.runAmong(fn, candidates, args)
                : b.among(fn, candidates, args);
    }
'''),
('''                java.util.function.Function<RelationalOperation,
                        SetNode> side = o -> {
                    SetNode t = translate(o);
                    return isScalar(o)
                            ? b.one(t) : t;
                };
                yield b.call(comparisonFn(cmp.op()), side.apply(cmp.left()), side.apply(cmp.right()));
''','''                SetNode left = translate(cmp.left());
                SetNode right = translate(cmp.right());
                yield b.call(comparisonFn(cmp.op()), isScalar(cmp.left()) ? b.one(left) : left,
                        isScalar(cmp.right()) ? b.one(right) : right);
'''),
('''                    b.call("hash", b.one(translate(call.args().get(0))), b.enumValue("meta::pure::functions::hash::HashType", java.util.Objects.requireNonNull(DYNA_HASH_TYPES.get(hashed))));
''','''                    b.call("hash", b.one(translate(call.args().get(0))),
                            b.enumValue("meta::pure::functions::hash::HashType",
                                    java.util.Objects.requireNonNull(DYNA_HASH_TYPES.get(hashed))));
'''),
('''                    yield b.call("adjust", b.one(translate(call.args().get(0))), b.one(translate(call.args().get(1))), b.enumValue("meta::pure::functions::date::DurationUnit", unit.toUpperCase(java.util.Locale.ROOT)));
''','''                    yield b.call("adjust", b.one(translate(call.args().get(0))), b.one(translate(call.args().get(1))),
                            b.enumValue("meta::pure::functions::date::DurationUnit",
                                    unit.toUpperCase(java.util.Locale.ROOT)));
'''),
('''            case RelationalOperation.ArrayLiteral arr -> b.many(arr.elements().stream()
                            .map(e -> {
                                SetNode value = translate(e);
                                return e instanceof RelationalOperation.Literal ? value : b.one(value);
                            })
                            .toList());
''','''            case RelationalOperation.ArrayLiteral arr -> {
                List<SetNode> values = new ArrayList<>(arr.elements().size());
                for (RelationalOperation element : arr.elements()) {
                    SetNode value = translate(element);
                    values.add(element instanceof RelationalOperation.Literal ? value : b.one(value));
                }
                yield b.many(values);
            }
'''),
],[(r'eachOne\(call\), pipeline\)','eachOne(call))',1)])
edit('SemiStructuredPath.java',[
('    static SetNode read(SetNode document, String path) {','    static SetNode read(BodyBuilder b, SetNode document, String path) {'),
('for (SetNode step : steps(path)) {','for (SetNode step : steps(b, path)) {'),
('SetNodes.platform("get", List.of(value, step))','b.call("get", value, step)'),
('    static List<SetNode> steps(String path) {','    private static List<SetNode> steps(BodyBuilder b, String path) {'),
('''            steps.add(element != null ? new SetNode.Whole(Long.parseLong(element))
                    : new SetNode.Text(name != null ? name : step.group("quoted")));
''','''            steps.add(element != null ? b.whole(Long.parseLong(element))
                    : b.text(name != null ? name : step.group("quoted")));
'''),
('import com.legend.compiler.spec.SetNodes;','import com.legend.compiler.spec.BodyBuilder;'),
])
