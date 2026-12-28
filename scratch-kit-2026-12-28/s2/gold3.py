import re,sys
src,out=sys.argv[1:3]; s=open(src).read()
def sub(a,b,n=1):
    global s
    assert s.count(a)==n,(s.count(a),a[:110]); s=s.replace(a,b)
sub('''        assertWritten(?, ?, "@sameTableTwoJoins_terminalColumnsPinTheirOwnSubRow@");''','''        assertWritten(normalizeViaPipeline(parsed), "::Person",
                "@sameTableTwoJoins_terminalColumnsPinTheirOwnSubRow@");''')
sub('''        FunctionDefinition plain = soleSynth(normalizeViaPipeline(
                com.legend.testing.Own.model(shared.replace("JOINTYPE ", ""))));
        FunctionDefinition inner = soleSynth(normalizeViaPipeline(
                com.legend.testing.Own.model(shared.replace("JOINTYPE", "(INNER)"))));

        assertWritten(?, plain, "@innerHopIsIsolatedNeverAParentFilter@");
''','''        assertEquals(written(normalizeViaPipeline(com.legend.testing.Own.model(shared.replace("JOINTYPE ", "")))),
                written(normalizeViaPipeline(com.legend.testing.Own.model(shared.replace("JOINTYPE", "(INNER)")))),
                "an (INNER) hop is isolated in the property's own subquery: no parent-row filter");
''')
sub('''        FunctionDefinition fnWithout = soleSynth(normalizeViaPipeline(
                com.legend.testing.Own.model(shared + mappingWithoutAnnotation)));
        FunctionDefinition fnWith = soleSynth(normalizeViaPipeline(
                com.legend.testing.Own.model(shared + mappingWithOuterAnnotation)));

        assertWritten(?, fnWithout, "@joinTypeAnnotation_acceptedAndProducesSameASTAsNoAnnotation@");
''','''        assertEquals(written(normalizeViaPipeline(com.legend.testing.Own.model(shared + mappingWithoutAnnotation))),
                written(normalizeViaPipeline(com.legend.testing.Own.model(shared + mappingWithOuterAnnotation))),
                "(OUTER) annotation must not affect the synth function -- "
                        + "join type is a Phase H concern, defaults to LEFT OUTER");
        // and the engine-refused spelling refuses HERE too, in engine's words
        String mappingWithLeftAnnotation = mappingWithOuterAnnotation.replace("(OUTER)", "(LEFT)");
        var ex = org.junit.jupiter.api.Assertions.assertThrows(com.legend.parser.ParseException.class,
                () -> com.legend.testing.Own.model(shared + mappingWithLeftAnnotation));
        assertTrue(ex.getMessage().contains("Unsupported join type 'LEFT'"));
''')
sub('''        assertWritten(twice, ?, "@relationalNormalizeIsIdempotent@");''','''        assertEquals(written(once), written(twice), "Two passes over a Relational mapping with filter + multi-hop "
                + "joins must yield equal synth functions");''')
sub('''        assertWritten(twice, ?, "@normalizeIsIdempotent@");''','''        assertEquals(written(once), written(twice));''')
sub('''        assertWritten(?, soleSynth, "@innerMappingFilterKeepsToTheRowsItsJoinFinds@");
''','''            String kept = written(normalizeViaPipeline(parsed)).get(0).lines()
                    .filter(step -> step.startsWith("->filter(")).findFirst().orElseThrow();
            assertTrue(kept.startsWith("->filter({row|" + filter.getValue() + "("), kept);
        }
''')
i=s.index('        assertWritten(normalized, fn, "@preNormalize_'); j=s.rfind('for (FunctionDefinition fn : lifted) {',0,i); k=s.rfind('\n',0,j)+1
# the comment above it goes too
while s[s.rfind('\n',0,k-1)+1:k].strip().startswith('//'): k=s.rfind('\n',0,k-1)+1
s=s[:k]+'        assertEquals(List.of("@pre1@", "@pre2@"), written(normalized));'+s[s.index('\n',i):]
i=s.index('        assertWritten(normalized, fn, "@m2mClassTypedBinding_mutual'); j=s.rfind('for (FunctionDefinition fn : ',0,i); k=s.rfind('\n',0,j)+1; print(repr(s[k-300:i+130]))
s=s[:k]+'        assertEquals(List.of("@mut1@", "@mut2@"), written(normalized));'+s[s.index('\n',i):]
i=s.index('        assertWritten(normalized, fn, "@allEmitted'); j=s.rfind('        Set<String> emitted = new TreeSet<>();',0,i)
s=s[:j]+'''        // a function whose code names nothing the catalog has does not compile
        String all = models.stream().flatMap(src -> written(normalizeViaPipeline(com.legend.testing.Own.model(src)))
                .stream()).collect(Collectors.joining("\\n"));
        // and the models do take each path: a step of its kind stands in one of them
        for (String step : List.of("->map(", "^", "#>{", ".all()", "->filter(", "->join(", "->navigate(", "->groupBy(",
                "->distinct(", "if(", "equal(", "sum(")) {
            assertTrue(all.contains(step), () -> "no function has a '" + step + "':\\n" + all);
        }'''+s[s.index('\n',i):]
# what stops a function, and a property
a=s.index('    private static String poisonReasons(ParsedModel parsed) {'); b=s.index('    /** Every compiled mapping\'s stamped poisons',a)
s=s[:a]+'''    private static String poisonReasons(ParsedModel parsed) {
        NormalizedModel normalized = normalizeViaPipeline(parsed);
        List<String> reasons = new ArrayList<>(poisonsOf(normalized).values());
        reasons.addAll(TypedCode.unwritten(Phases.context(normalized)).values());
        return String.join(" ;; ", reasons);
    }

    /** The functions of the sets that hold a line lite cannot write, each with the reason in its line's place. */
    private static String unsupported(ParsedModel parsed) {
        return written(normalizeViaPipeline(parsed)).stream().filter(code -> code.contains("<not supported: "))
                .collect(Collectors.joining(" ;; "));
    }

    /** {@code fn}, a function a mapping of {@code normalized} is realized as, is {@code code} once compiled. */
    private static void assertWritten(NormalizedModel normalized, FunctionDefinition fn, String code) {
        assertEquals(code, TypedCode.of(Phases.context(normalized), fn.qualifiedName()));
    }

    /** {@link #assertWritten(NormalizedModel, FunctionDefinition, String)} of the function whose name ends in
     *  {@code name}. */
    private static void assertWritten(NormalizedModel normalized, String name, String code) {
        assertWritten(normalized, liftedFunctions(normalized).stream().filter(fn -> fn.qualifiedName().endsWith(name))
                .findFirst().orElseThrow(), code);
    }

    /** The functions the mappings of {@code normalized} are realized as, compiled. */
    private static List<String> written(NormalizedModel normalized) {
        ModelContext model = Phases.context(normalized);
        return liftedFunctions(normalized).stream().map(fn -> TypedCode.of(model, fn.qualifiedName())).toList();
    }

'''+s[b:]
# helpers no test calls any more
def member(name):
    m=re.search(r'\n(?:    /\*\*(?:(?!\*/).)*?\*/\n)?(?:    @\w+[^\n]*\n)*    private static (?:<\w+> )?[\w<>\[\],. ]+ '+name+r'\((?:.|\n)*?\n    }\n',s,re.S); return m
again=True; gone=[]
while again:
    again=False
    for n in sorted(set(re.findall(r'    private static (?:<\w+> )?[\w<>\[\],. ]+ (\w+)\(',s))):
        m=member(n)
        if m is None: print('no body found',n); continue
        rest=s[:m.start()]+s[m.end():]
        if not re.search(r'[^\w.]'+n+r'\(|::'+n+r'\b',rest): s=s[:m.start()]+'\n'+s[m.end():].lstrip('\n') if False else rest; gone.append(n); again=True
print('gone',gone)
# imports
for imp in re.findall(r'^import (?:static )?[\w.]+\.(\w+);$',s,re.M):
    if len(re.findall(r'\b'+imp+r'\b',s))==1: s=re.sub(r'^import (?:static )?[\w.]+\.'+imp+r';\n','',s,flags=re.M)
for imp in ('com.legend.compiler.element.ModelContext','com.legend.testing.Phases','com.legend.testing.TypedCode'):
    if 'import '+imp+';' not in s: s=s.replace('import com.legend.compiler.ModelBuilder;\n','import com.legend.compiler.ModelBuilder;\nimport '+imp+';\n',1)
open(out,'w').write(s); print(s.count('\n'),'lines;', 'PureWriter' in s)
