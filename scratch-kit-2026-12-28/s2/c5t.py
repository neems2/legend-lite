# the tests that read Pure text or the deleted comparison, other than MappingNormalizerTest
import re
T='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/test/java/com/legend/'
files={}
def rd(p):
    files.setdefault(p,open(T+p).read()); return files[p]
def sub(p,a,b,n=1):
    s=rd(p); assert s.count(a)==n,(p,s.count(a),a[:120]); files[p]=s.replace(a,b)
def cut(p,a,b,new):
    s=rd(p); i=s.index(a); j=s.index(b,i); files[p]=s[:i]+new+s[j:]
# ---- the comparison of a set written after its parent with the same set written alone
p='compiler/spec/ExtendedSetTypings.java'
cut(p,'/**\n * The comparison behind','public final class ExtendedSetTypings {','''/**
 * What a set that extends another is written as, compared with what it would be alone: every function a model's
 * mappings are written as, compiled as the type-checker compiles it (a set takes the parts its parent's writing left,
 * {@link BodyWriter#after}) and compiled with no parent to take from. The two are the same tree, node for node, the
 * identities of one standing one to one for the identities of the other; and a set that extends another shares no
 * identity with its parent. A test of a model asks for {@link #of} and reads what differs.
 */
''')
sub(p,'''        SpecCompiler asTyped = new SpecCompiler(ctx);
        SpecCompiler whole = new SpecCompiler(ctx);
''','''        SpecCompiler compiler = new SpecCompiler(ctx);
        SpecCompiler alone = new SpecCompiler(ctx);
''')
sub(p,'''                functions++;
                Object a = typed(() -> whole.compileWhole(fn));
                Object b = typed(() -> asTyped.compile(fn));
''','''                functions++;
                Object a = compiled(alone, alone(fn));
                Object b = compiled(compiler, fn);
''')
sub(p,'''                TypedFunction parent = ExtendedSet.parentOf(fn, ctx);
''','''                TypedFunction parent = parentOf(fn, ctx);
''')
sub(p,'''                if (!(b instanceof CompiledFunction child) || !(typed(() -> asTyped.compile(parent))
                        instanceof CompiledFunction typedParent)) {
''','''                if (!(b instanceof CompiledFunction child)
                        || !(compiled(compiler, parent) instanceof CompiledFunction typedParent)) {
''')
sub(p,'ExtendedSet.sameRows(child, typedParent)','sameRows(child, typedParent)')
cut(p,'    private static Object typed(java.util.function.Supplier<CompiledFunction> typing) {','    /** Every node of {@code tree}','''    /** {@code fn} compiled, or what it raises. */
    private static Object compiled(SpecCompiler compiler, TypedFunction fn) {
        try {
            return compiler.compile(fn);
        } catch (RuntimeException e) {
            return e;
        }
    }

    /** {@code fn} with its body written after no other. */
    private static TypedFunction alone(TypedFunction fn) {
        if (!(fn.body().orElse(null) instanceof BodyWriter writer)) {
            return fn;
        }
        BodyWriter byItself = writer::write;
        return new TypedFunction(fn.qualifiedName(), fn.typeParameters(), fn.multiplicityParameters(), fn.parameters(),
                fn.returnType(), fn.returnMultiplicity(), Optional.of(byItself), fn.isNative(), fn.definition(),
                fn.id());
    }

    /** The function of the set {@code fn}'s set extends; null where it extends none. */
    private static @com.legend.base.Nullable TypedFunction parentOf(TypedFunction fn, ModelContext ctx) {
        String name = fn.body().orElse(null) instanceof BodyWriter writer ? writer.after() : null;
        List<TypedFunction> named = name == null ? List.of() : List.copyOf(ctx.findFunction(name));
        return named.size() == 1 ? named.get(0) : null;
    }

    /** Whether the two sets map rows of one type. */
    private static boolean sameRows(CompiledFunction a, CompiledFunction b) {
        return a.body().get(0) instanceof TypedMap x && b.body().get(0) instanceof TypedMap y
                && x.mapper().info().equals(y.mapper().info());
    }

''')
# a compiled function is compared by its body: the function itself holds what writes it
sub(p,'''                String at = difference(a, b, "body",''','''                String at = difference(a instanceof CompiledFunction x ? x.body() : a,
                        b instanceof CompiledFunction y ? y.body() : b, "body",''')
p='compiler/spec/ExtendedSetTest.java'
s=rd(p); i=s.index('/**\n'); j=s.index('class ExtendedSetTest'); print(s[i:j])
p='integration/ExtendedSetCorpusTest.java'
cut(p,'/**\n * A SET THAT EXTENDS','class ExtendedSetCorpusTest','''/**
 * A SET THAT EXTENDS ANOTHER IS WRITTEN AS IT WOULD BE ALONE, OVER THE STRESS CORPUS: every function the corpus's
 * mappings are written as, compiled as the type-checker compiles it (a set that extends another takes the parts its
 * parent's writing left) and with no parent to take from, is the same tree but for identities, which stand one to one;
 * and every set that maps rows of its parent's type does take a part of it, so the comparison is of the thing meant.
 * One whose own join or ~distinct makes its rows another type is written whole.
 */
''')
import sys
if '--write' in sys.argv:
    for p,s in files.items(): open(T+p,'w').write(s)
    print('written',list(files))
