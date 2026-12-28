# the tests about the names in written code, the convergence and the closure
import re,sys
T='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/test/java/com/legend/'
files={}
def rd(p):
    files.setdefault(p,open(T+p).read()); return files[p]
def sub(p,a,b,n=1):
    s=rd(p); assert s.count(a)==n,(p,s.count(a),a[:120]); files[p]=s.replace(a,b)
def cut(p,a,b,new):
    s=rd(p); i=s.index(a); j=s.index(b,i); files[p]=s[:i]+new+s[j:]
p='normalizer/WrittenNamesTest.java'
cut(p,'/**\n * WHAT A MAPPING','class WrittenNamesTest','''/**
 * WHAT THE NAMES IN A MAPPING'S TEXT ARE WRITTEN AS, site by site: a function its relational text names is the one its
 * section's imports give it, a platform function the platform's, a type its own. A name nothing gives a meaning is
 * refused where the function that reads it is compiled.
 */
''')
cut(p,'    /** The one statement of {@code function} as Pure text','    @Test\n    void aFunctionTheMappingsTextNames','''    /** The code of {@code function} of {@code model}, compiled. */
    private static String written(String model, String function) {
        return TypedCode.of(Compiler.buildModel(com.legend.testing.Own.model(model)), function);
    }

    /** What a compile of {@code model} says of {@code function}. */
    private static String refused(String model, String function) {
        return Compiler.compileFailures(model, com.legend.compiler.spec.edition.Edition.LITE).stream()
                .map(e -> String.valueOf(e.getMessage())).filter(m -> m.startsWith("in function '" + function + "'"))
                .findFirst().orElseThrow();
    }

''')
s=rd(p)
i=s.index('    void aFunctionNoSectionImportsStaysThePlatformsOrNobodys() {'); j=s.index('\n    }\n',i)
files[p]=s[:i]+s[i:j].replace('        String text = written("""','        String refused = refused("""').replace('''
        assertTrue(text.contains("twice(") && !text.contains("f::twice("), text);''','''
        assertTrue(refused.contains("unknown function 'twice'"), refused);''')+s[j:]
cut(p,'    private static String statement(ModelContext ctx, String function) {','    @Test\n    void aPlatformFunctionAViews','')
cut(p,'    /** A database\'s section imports nothing, so','    /** Two faults in one line','''    /** A database's section imports nothing, so a view's text is one text whichever mapping reads it. */
    @Test
    void aViewsTextIsResolvedInItsDatabasesSection_neverInTheReadingMappings() {
        for (String function : List.of("m::DB$view$V", "m::M$class$m::P")) {
            String refused = refused(READS_THE_VIEW + VIEW_OVER_A_FUNCTION_OF_THE_MODEL, function);
            assertTrue(refused.contains("unknown function 'twice'"), refused);
        }
    }

''')
p='normalizer/LegacyCleanSheetConvergenceTest.java'
sub(p,'''            assertEquals(PureWriter.body(liftedFn(lm, fqn)), PureWriter.body(liftedFn(cm, fqn)),
''','''            assertEquals(TypedCode.of(Phases.context(lm), fqn), TypedCode.of(Phases.context(cm), fqn),
''')
sub(p,'''                s.memberName(), s.forwardProperty(), false, s.wall());''','''                s.memberName(), s.forwardProperty(), false);''')
p='normalizer/MappedInClosureTest.java'
sub(p,'''        java.util.Map<String, Object> out = new java.util.TreeMap<>();
''','''        java.util.Map<String, Object> out = new java.util.TreeMap<>();
        ModelContext model = Phases.context(m);
''')
sub(p,'PureWriter.body(fd)','TypedCode.of(model, fd.qualifiedName())')
IMP={'com.legend.testing.TypedCode':'TypedCode','com.legend.testing.Phases':'Phases','com.legend.compiler.element.ModelContext':'ModelContext'}
for p in list(files):
    s=files[p]
    for f,n in IMP.items():
        body=re.sub(r'^import .*$','',s,flags=re.M)
        if re.search(r'(?<![\w.])'+n+r'\b',body) and f'import {f};' not in s:
            k=s.index('import '); s=s[:k]+f'import {f};\n'+s[k:]
    for full in re.findall(r'^import ([\w.]+);$',s,re.M):
        n=full.split('.')[-1]
        if len(re.findall(r'\b'+n+r'\b',re.sub(r'^import .*$','',s,flags=re.M)))==0: s=s.replace(f'import {full};\n','')
    lines=s.split('\n'); 
    files[p]=s
if '--write' in sys.argv:
    for p,s in files.items(): open(T+p,'w').write(s)
print('ok',list(files))
