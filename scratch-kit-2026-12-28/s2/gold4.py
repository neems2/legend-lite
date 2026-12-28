import re,sys
T='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/test/java/com/legend/'
def ed(p,f):
    s=open(T+p).read(); t=f(s); open(T+p,'w').write(t); return t
def one(s,a,b,n=1):
    assert s.count(a)==n,(s.count(a),a[:140]); return s.replace(a,b)
def norm(s):
    # the model a test's functions are compiled in is its own text's, built as a module
    s=re.sub(r'assertWritten\(normalizeViaPipeline\(parsed\), ','assertWritten(parsed, ',s)
    s=re.sub(r'assertWritten\(normalized, ','assertWritten(parsed, ',s)
    s=re.sub(r'written\(normalizeViaPipeline\(((?:[^()]|\([^()]*\)|\((?:[^()]|\([^()]*\))*\))*)\)\)',r'written(\1)',s)
    s,n=re.subn(r'        NormalizedModel once = normalizeViaPipeline\(parsed\);\n        NormalizedModel twice = normalizeViaPipeline\(parsed\);\s*\n        assertEquals\(written\(once\), written\(twice\)','        assertEquals(written(parsed), written(parsed)',s); assert n==2,n
    s=s.replace('), written(normalized));','), written(parsed));')
    s=one(s,'''        reasons.addAll(TypedCode.unwritten(Phases.context(normalized)).values());''','''        reasons.addAll(TypedCode.unwritten(Compiler.buildModule(parsed).context()).values());''')
    a=s.index('    /** {@code fn}, a function a mapping of {@code normalized}'); b=s.index("    /** Every compiled mapping's stamped poisons",a)
    s=s[:a]+'''    /** {@code fn}, a function a mapping of {@code parsed} is realized as, is {@code code} once compiled. */
    private static void assertWritten(ParsedModel parsed, FunctionDefinition fn, String code) {
        assertEquals(code, TypedCode.of(Compiler.buildModule(parsed).context(), fn.qualifiedName()));
    }

    /** {@link #assertWritten(ParsedModel, FunctionDefinition, String)} of the function whose name ends in
     *  {@code name}. */
    private static void assertWritten(ParsedModel parsed, String name, String code) {
        assertWritten(parsed, liftedFunctions(normalizeViaPipeline(parsed)).stream()
                .filter(fn -> fn.qualifiedName().endsWith(name)).findFirst().orElseThrow(), code);
    }

    /** The functions the mappings of {@code parsed} are realized as, compiled. */
    private static List<String> written(ParsedModel parsed) {
        ModelContext model = Compiler.buildModule(parsed).context();
        return liftedFunctions(normalizeViaPipeline(parsed)).stream()
                .map(fn -> TypedCode.of(model, fn.qualifiedName())).toList();
    }

'''+s[b:]
    s=s.replace('import com.legend.testing.Phases;\n','')
    if 'import com.legend.Compiler;' not in s: s=s.replace('import com.legend.compiler.RelationalKinds;\n','import com.legend.Compiler;\nimport com.legend.compiler.RelationalKinds;\n',1)
    return s
t=ed('normalizer/MappingNormalizerTest.java',norm)
print([l.strip()[:140] for l in t.split('\n') if 'normalizeViaPipeline(' in l and ('written(' in l or 'Written(' in l)])
print([l.strip()[:140] for l in t.split('\n') if 'Phases' in l])
def conv(s):
    s=one(s,'TypedCode.of(Phases.context(lm), fqn), TypedCode.of(Phases.context(cm), fqn)','''TypedCode.of(Compiler.buildModel(com.legend.testing.Own.model(legacy)), fqn),
                    TypedCode.of(Compiler.buildModel(com.legend.testing.Own.model(clean)), fqn)''')
    s=s.replace('import com.legend.testing.Phases;\n','')
    return s if 'import com.legend.Compiler;' in s else s.replace('import ','import com.legend.Compiler;\nimport ',1)
ed('normalizer/LegacyCleanSheetConvergenceTest.java',conv)
def clos(s):
    i=s.index('    /** Every synthesized function, FQN -> body'); j=s.index('    private static MappingDefinition mapping(',i)
    s=s[:i]+'''    /** The code of every function the mappings of {@code src} are realized as: the thing an order-dependent
     *  synthesis would actually change. */
    private static Map<String, String> functions(String src) {
        ModelContext model = Compiler.buildModel(com.legend.testing.Own.model(src));
        Map<String, String> out = new java.util.TreeMap<>();
        for (String fqn : model.functionFqns()) {
            if (fqn.startsWith("w::") && fqn.contains("$")) {
                out.put(fqn, TypedCode.of(model, fqn));
            }
        }
        return out;
    }

'''+s[j:]
    s=one(s,'liftedBodies(a), liftedBodies(b),','functions(CLASSES + IMPLYING + UNRELATED), functions(CLASSES + UNRELATED + IMPLYING),')
    s=one(s,'liftedBodies(c), liftedBodies(d),','functions(CLASSES + UNRELATED + INCLUDER), functions(CLASSES + INCLUDER + UNRELATED),')
    s=s.replace('import com.legend.testing.Phases;\n','')
    return s if 'import com.legend.Compiler;' in s else s.replace('import ','import com.legend.Compiler;\nimport ',1)
ed('normalizer/MappedInClosureTest.java',clos)
ed('normalizer/AssociationConditionTest.java',lambda s:one(s,'import com.legend.model.SetNode;\n',''))
