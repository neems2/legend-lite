def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
R='core/src/main/java/com/legend/'
sub(R+'compiler/spec/typed/TypedRefusal.java',[
(''' * A RELATIONAL SET'S PROPERTY THE TYPER REFUSED (the normalizer on demand; the user's ruling of 2026-12-17, "Agree with
 * six as recommended", and the design's amendment of 2026-12-18; register relational-mapping-type-at-compile): in the
 * constructor a relational set's function builds, the value of one property whose code the typer refused -- a value of
 * another type than the property's, a multiplicity it cannot fill, a call lite does not know -- left in the value's
 * place, typed as the property is declared. The set's other properties stand, so a query that does not read this one
 * answers; one that reads it is refused with its error where the query is resolved
 * ({@code resolver.StoreEscapees}, the store-only nodes' post-condition), before anything is planned: the refusal
 * lands on its property, at use. A relational set's function is typed when a query first reads its set, in every
 * edition; on the compile route in lite's edition alone, which reports each refusal there as the model's error
 * ({@code SpecCompiler.checkEveryBody}: the compile check by edition, the design's amendment of 2026-12-18). A call lite
 * does not know ({@link #unsupported}) is refused as not supported, since it may be a function lite lacks.
 *
 * <p>The typer writes one for a relational set function's constructor alone ({@code compiler.spec.NewChecker} under
 * {@code Env#setFunction}); a body the user wrote as Pure, an M2M set's included, it refuses whole. The resolver writes
 * one for an M2M set's property whose transform types and it cannot compose over the source's rows, or that the set maps
 * by more than one line ({@code resolver.ClassSources}): refused at use too, as not supported.
''',''' * A SET'S PROPERTY THAT IS REFUSED (register relational-mapping-type-at-compile): in the constructor a set's function
 * builds, the value of one property lite cannot write or type, left in the value's place and typed as the property is
 * declared. The set's other properties stand, so a query that does not read this one answers; one that reads it is
 * refused with its error where the query is resolved ({@code resolver.StoreEscapees}, the store-only nodes'
 * post-condition), before anything is planned: the refusal lands on its property, at use.
 *
 * <p>The typer writes one ({@code compiler.spec.NewChecker} under {@code Env#leaves}) in any set's constructor for a
 * line lite does not support, and in a relational set's for any other error of a line too: a value of another type than
 * the property's, a multiplicity it cannot fill, a call lite does not know. An error in a set the user wrote as Pure
 * refuses the set's function whole. A relational set's function is typed when a query first reads its set, in every
 * edition, and on the compile route in lite's edition alone, which reports there each refusal that is the model's error
 * ({@code SpecCompiler.checkEveryBody}). A call lite does not know ({@link #unsupported}) is refused as not supported,
 * since it may be a function lite lacks. The resolver writes one for an M2M set's property whose transform types and it
 * cannot compose over the source's rows, or that the set maps by more than one line ({@code resolver.ClassSources}):
 * refused at use too, as not supported.
'''),
])
sub(R+'compiler/spec/SpecCompiler.java',[
('''    /** {@code refused}: a relational set's function's refusals, added as the typer writes each; null for any other''',
 '''    /** {@code refused}: a set's function's refusals, added as the typer writes each; null for any other'''),
])
sub(R+'compiler/spec/Env.java',[
('''    /** Whether this is the body of a relational set's function. */
    public boolean setFunction() {
''','''    /** Whether this is the body of a relational set's function. */
    boolean relationalSet() {
'''),
])
sub(R+'compiler/spec/NewChecker.java',[
('env.setFunction()','env.relationalSet()',2),
])
