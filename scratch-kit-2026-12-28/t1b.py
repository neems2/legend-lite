import re
def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
T='core/src/test/java/com/legend/'
old="!! MappingResolutionException: runtime 't::RT' has 0 mappings binding class 'explode::P' (of 1 candidates); class-query dispatch needs exactly one; 't::M' failed to normalize this class: M2M explosion 'k*'"
sub('core/src/test/resources/worked-answers/mapped-features.txt',[(old,"!! NotImplementedException: property 'k' of 'explode::P' is not supported: M2M explosion 'k*'",4)])
p=T+'normalizer/MappingNormalizerTest.java'
s=open(p,encoding='utf-8').read()
def method(name, edit):
    global s
    i=s.index('void '+name+'('); j=s.index('\n    }\n',i)
    b=s[i:j]; n=edit(b); assert n!=b,name
    s=s[:i]+n+s[j:]
for m in ['joinPmThirdTableRejected','embeddedPM_innerJoinSubPM_throws','sameTableTwoJoins_bareColumnRefIsAmbiguousAndThrows','m2mLocalProperty_poisonsAccurately_evenOnNameCollision','m2mExplosion_poisonsAccurately_evenWhenMultiplicityWouldPass']:
    method(m, lambda b: b.replace('poisonReasons(parsed)','unsupported(parsed)'))
def otherwise(b):
    b=b.replace('''        // per-class fault isolation: recorded as a POISON on the compiled
        // mapping's facts, raised at use
        String reason = poisonsOf(normalizeViaPipeline(parsed)).get("my::M::model::Person");
        assertTrue(reason != null && reason.contains("model::Firm"),
                () -> "Expected a poisoned binding naming the unmapped target class; got: " + reason);''','''        String reason = unsupported(parsed);
        assertTrue(reason.contains("model::Firm"),
                () -> "Expected the line's gap naming the unmapped target class; got: " + reason);''')
    return b
method('otherwiseEmbedded_unmappedTargetClassThrows', otherwise)
a='''    /** Every compiled mapping's stamped poisons, keyed {@code mapping::key}
'''
assert s.count(a)==1
s=s.replace(a,'''    /** The functions of the sets that hold a line lite cannot write, each with the reason in its line's place. */
    private static String unsupported(ParsedModel parsed) {
        return liftedFunctions(normalizeViaPipeline(parsed)).stream()
                .map(fn -> String.valueOf(PureWriter.body(fn.body()))).filter(body -> body.contains("not supported: "))
                .collect(java.util.stream.Collectors.joining(" ;; "));
    }

'''+a)
open(p,'w',encoding='utf-8').write(s)
p=T+'normalizer/MappingRecordTest.java'
sub(p,[
('''        String poison = module(text).context().mappingPoison("w::M", "w::Person").orElseThrow().reason();
        assertTrue(poison.contains("Join 'PersonToView' reads no table other than its source 'PERSON'"), poison);
''','''        String refused = refused(text, "manager");
        assertTrue(refused.contains("Join 'PersonToView' reads no table other than its source 'PERSON'"), refused);
'''),
('''        String poison = module(text).context().mappingPoison("w::M", "w::Person").orElseThrow().reason();
        assertTrue(poison.contains("ColumnRef references table 'FIRM' not in scope"), poison);
''','''        String refused = refused(text, "name");
        assertTrue(refused.contains("ColumnRef references table 'FIRM' not in scope"), refused);
'''),
('@DisplayName("a join between a view and the table it reads is a gap of lite\'s: the model compiles, the set is refused")','@DisplayName("a join between a view and the table it reads is a gap of lite\'s: the model compiles, the property is refused")'),
('@DisplayName("an expression reading a table it never joins is a gap of lite\'s: the model compiles, the set is refused")','@DisplayName("an expression reading a table it never joins is a gap of lite\'s: the model compiles, the property is refused")'),
('''    private static Compiler.BuiltModule module(String text) {
''','''    /** The one refusal in the function of {@code w::Person}'s set, as a query that reads its {@code property} has it. */
    private static String refused(String text, String property) {
        ModelContext ctx = Compiler.compileModel(text);
        SpecCompiler compiler = new SpecCompiler(ctx);
        List<TypedRefusal> refusals = compiler.refusals(compiler.compile(
                ctx.findFunction("w::M$class$w::Person").iterator().next()));
        assertEquals(List.of(property), refusals.stream().map(TypedRefusal::property).toList());
        return refusals.get(0).atUse().getMessage();
    }

    private static Compiler.BuiltModule module(String text) {
'''),
('''import com.legend.Compiler;
import com.legend.error.LegendCompileException;
''','''import com.legend.Compiler;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.spec.SpecCompiler;
import com.legend.compiler.spec.typed.TypedRefusal;
import com.legend.error.LegendCompileException;
'''),
])
