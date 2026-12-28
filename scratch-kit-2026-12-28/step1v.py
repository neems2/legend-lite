def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('core/src/main/java/com/legend/normalizer/MappingNormalizer.java',[
('''                        ledger.poison(new PoisonKey.ForSet(cm.className(),
                                ResolvedMapping.idOf(cm)), Withheld.by(e));
''','''                        ledger.poison(new PoisonKey.ForSet(cm.className(),
                                ResolvedMapping.idOf(cm)), Withheld.by(e));
                        if (e instanceof NotImplementedException gap) {
                            lifted.add(unwritten(md, cm, true, gap));
                        }
'''),
('''                ledger.withhold(cm, Withheld.by(e));
                continue;
''','''                ledger.withhold(cm, Withheld.by(e));
                if (e instanceof NotImplementedException gap) {
                    lifted.add(unwritten(md, cm, false, gap));
                }
                continue;
'''),
('''            case ClassMapping.RelationFunction rf -> new com.legend.model.NodeBody(synthRelationFunction(md, rf));
        };
        return new FunctionDefinition(
''','''            case ClassMapping.RelationFunction rf -> new com.legend.model.NodeBody(synthRelationFunction(md, rf));
        };
        return classFunction(md, cm, setDiscriminated, body);
    }

    /** The function of a set lite cannot write: its signature, so that what names the set still types (a union it is
     *  a member of, a link to it), and the gap, which whatever needs its rows meets. */
    private static FunctionDefinition unwritten(ResolvedMapping md, ClassMapping cm, boolean setDiscriminated,
            NotImplementedException gap) {
        FunctionDefinition declared = classFunction(md, cm, setDiscriminated,
                com.legend.model.FunctionBody.of(List.of()));
        FunctionDefinition.Synthesized from = java.util.Objects.requireNonNull(declared.synthesizedFrom());
        return declared.withSynthesizedFrom(from.withWall(new NotImplementedException(
                "the " + from.describe() + " is not supported: " + gap.getMessage(), gap)));
    }

    private static FunctionDefinition classFunction(ResolvedMapping md, ClassMapping cm, boolean setDiscriminated,
            com.legend.model.FunctionBody body) {
        return new FunctionDefinition(
'''),
])
sub('core/src/main/java/com/legend/model/FunctionDefinition.java',[
('''         *  the body meets the wall. A store view's lift is the one writer (views follow the edition, 2026-12-19: both
         *  upstream compilers compile a view whatever its columns' expressions, so a view lite cannot lift fails no
         *  build; check what is asked, 2026-12-20: lite's edition refuses the model's error at compile, every edition
         *  at the first query that needs the view's rows). */
''','''         *  the body meets the wall. Its writers are a store view's lift (views follow the edition, 2026-12-19: both
         *  upstream compilers compile a view whatever its columns' expressions, so a view lite cannot lift fails no
         *  build; check what is asked, 2026-12-20: lite's edition refuses the model's error at compile, every edition
         *  at the first query that needs the view's rows) and a mapping's set whose rows lite cannot write. */
'''),
])
sub('core/src/main/java/com/legend/compiler/spec/typed/TypedViewRelation.java',[
('''    /** The refusal of whatever needs the rows of a view lite did not lift ({@code Synthesized#withWall}): a gap of
     *  lite's, the view named as not supported in the lift's words, or an error of the model raised at run; null for
     *  a view that was lifted and for every other function. ONE reader of the wall. */
''','''    /** The refusal of whatever needs the rows of a view, or of a mapping's set, lite did not write ({@code
     *  Synthesized#withWall}): a gap of lite's, the element named as not supported, or an error of the model raised
     *  at run; null for a function that was written. ONE reader of the wall. */
'''),
('''        FunctionDefinition.Synthesized from = fd.synthesizedFrom();
        if (from == null || from.hat() != SynthHat.VIEW) {
            return null;
        }
        return from.wall();
''','''        FunctionDefinition.Synthesized from = fd.synthesizedFrom();
        return from == null ? null : from.wall();
'''),
])
sub('core/src/main/java/com/legend/compiler/spec/SpecCompiler.java',[
('''        // a store view lite did not lift has no body to type: what needs it meets the view's wall (a gap of lite's,
        // or the model's error raised at run)
        RuntimeException viewWall = com.legend.compiler.spec.typed.TypedViewRelation.wallOf(fn);
        if (viewWall != null) {
            throw viewWall;
        }
''','''        // a view or a set lite did not write has no body to type: what needs it meets the wall (a gap of lite's, or
        // the model's error raised at run)
        RuntimeException wall = com.legend.compiler.spec.typed.TypedViewRelation.wallOf(fn);
        if (wall != null) {
            throw wall;
        }
'''),
])
sub('core/src/main/java/com/legend/resolver/ClassSources.java',[
('''        if (!(target instanceof com.legend.compiler.spec.typed.TypedUserCall uc)) {
            return null;
        }
        MappingDefinition.ClassBinding cb = findBindingByFunction(mapping,
                uc.callee().qualifiedName(), new LinkedHashSet<>());
        return cb == null ? null : setIdOf(cb);
    }
''','''        if (!(target instanceof com.legend.compiler.spec.typed.TypedUserCall uc)) {
            return null;
        }
        MappingDefinition.ClassBinding cb = routed(mapping, uc);
        return cb == null ? null : setIdOf(cb);
    }

    /** The binding of the set whose function {@code call}, a route's target, calls: null where {@code mapping} and
     *  its includes have none, and lite's gap where it could not write the set. */
    private MappingDefinition.@com.legend.base.Nullable ClassBinding routed(MappingDefinition mapping,
            com.legend.compiler.spec.typed.TypedUserCall call) {
        RuntimeException wall = com.legend.compiler.spec.typed.TypedViewRelation.wallOf(call.callee());
        if (wall != null) {
            throw wall;
        }
        return findBindingByFunction(mapping, call.callee().qualifiedName(), new LinkedHashSet<>());
    }
'''),
('''            MappingDefinition.ClassBinding cb = findBindingByFunction(mapping,
                    uc.callee().qualifiedName(), new LinkedHashSet<>());
            if (cb == null) {
                throw new MappingResolutionException("route target '"
''','''            MappingDefinition.ClassBinding cb = routed(mapping, uc);
            if (cb == null) {
                throw new MappingResolutionException("route target '"
'''),
('''    /** A binding's set id — {@link com.legend.model.SetId}, the one rule. */
''','''    /** The binding of the set {@code setId}, a member of an operation of {@code classFqn}. */
    MappingDefinition.ClassBinding memberOf(MappingDefinition mapping, String classFqn, String setId) {
        MappingDefinition.ClassBinding member = findBindingBySetId(mapping, setId, new LinkedHashSet<>());
        if (member != null) {
            return member;
        }
        Withheld why = withheldSet(mapping, setId, new LinkedHashSet<>());
        throw Withheld.refusing(new MappingResolutionException("operation '" + classFqn + "' names member set '"
                + setId + "', which mapping '" + mapping.qualifiedName() + "' and its includes do not bind"
                + (why == null ? "" : " (" + why.reason() + ")"), classFqn), why);
    }

    /** Why the set {@code setId}, of any class, has no binding in {@code mapping}'s closure, where one writes it. */
    private @com.legend.base.Nullable Withheld withheldSet(MappingDefinition mapping, String setId,
            java.util.Set<String> seen) {
        if (!seen.add(mapping.qualifiedName())) {
            return null;
        }
        Withheld why = mapping.facts().withheldSet(setId);
        for (MappingInclude inc : mapping.includes()) {
            MappingDefinition included = why != null ? null : ctx.findMapping(inc.mappingPath()).orElse(null);
            why = included == null ? why : withheldSet(included, setId, seen);
        }
        return why;
    }

    /** A binding's set id — {@link com.legend.model.SetId}, the one rule. */
'''),
])
sub('core/src/main/java/com/legend/resolver/StackBuilder.java',[
('''            MappingDefinition.ClassBinding cb = sources.findBindingBySetId(mapping, setId,
                    new LinkedHashSet<>());
            if (cb == null) {
                throw new MappingResolutionException("operation '" + classFqn + "' names member set '"
                        + setId + "', which mapping '" + mappingFqn
                        + "' and its includes do not bind", classFqn);
            }
''','''            MappingDefinition.ClassBinding cb = sources.memberOf(mapping, classFqn, setId);
'''),
('''            if (m != null) {
                collectLeafSetIds(mapping, m, out, seen);
            }
''','''            if (m != null) {
                collectLeafSetIds(mapping, m, out, seen);
            } else {
                out.add(setId);     // a member lite could not write: a route to it is no route to nothing
            }
'''),
])
