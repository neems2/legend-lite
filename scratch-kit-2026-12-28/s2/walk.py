import sys; sys.path.insert(0,'/tmp/claude-0/s/042001204567/scratchpad/s6/s2')
from lib import *
p=F('JoinChainEmission')
p.r('''    }
        return SetNodes.platform("project", List.of(src,
                new SetNode.Cols(baseCols)));
    }
''','''    }
''')
p.r('''            RelationalOperation joinCond = place.on();
            if (prevAlias == null) {
                collectColumnsOf(p.main.table(), joinCond, p.joinKeys);
            }
''','''            RelationalOperation joinCond = place.on();
            if (prevAlias == null) {
                collectColumnsOf(p.main.table(), joinCond, p.joinKeys);
            }
            if (p.groupKeys != null) {
                String of = Objects.requireNonNull(md, "a grouped set is a mapping's").qualifiedName();
                if (!emitNavigate || several != null) {
                    throw new NotImplementedException("~groupBy Join PM '" + propName
                            + "' did not emit a single navigate step; mapping=" + of);
                }
                joinCond = GroupBySynthesis.overKeys(joinCond, p.main.table(), p.groupKeys, propName, of);
            }
''')
p.save()
p=F('Pipeline')
i=p.s.index("    /** Of a {@code ~groupBy} set, the grouped row's column each property reads")
p.s=p.s[:i]+'''    /** Of a {@code ~groupBy} set whose rows are grouped, the name each column of the main table that is a key has in
     *  them; null of any other rows. */
    @com.legend.base.Nullable Map<String, String> groupKeys;
'''+p.s[i:]
p.save()
p=F('GroupBySynthesis')
i=p.s.index("    static SetNode applyGroupBy("); i=p.s.rfind("    /**",0,i)
p.s=p.s[:i]+'''    /** The condition {@code on} of a link of a grouped set, over the grouped rows: what it reads of the set's
     *  {@code table} it reads by the name the key has in them. A column that is no key is a gap. */
    static RelationalOperation overKeys(RelationalOperation on, String table, Map<String, String> keys,
            @com.legend.base.Nullable String property, String mapping) {
        if (on instanceof RelationalOperation.ColumnRef c
                && MappingNormalizer.canonicalTable(c.table()).equals(table)) {
            String key = keys.get(c.column());
            if (key == null) {
                throw new NotImplementedException("~groupBy Join PM '" + property + "' joins on column '" + c.column()
                        + "', which is not a ~groupBy key — a grouped set cannot be navigated on a non-key; mapping="
                        + mapping);
            }
            return new RelationalOperation.ColumnRef(c.databaseName(), c.table(), key);
        }
        return on.mapChildren(o -> overKeys(o, table, keys, property, mapping));
    }

'''+p.s[i:]
p.r('''        Columns columns = columnsOf(rcm);
        p.groupedColumns.putAll(columns.read());
''','''        Columns columns = columnsOf(rcm);
        p.groupedColumns.putAll(columns.read());
''')
p.save()
p=F('RelOpTranslator')
p.r("        if (value instanceof Boolean b) return b.truth(b);","        if (value instanceof Boolean t) return b.truth(t);")
p.r("    /** Whether {@code op} is the store's {@code sqlNull()}. */",'''    /** {@code op}, the value of a Boolean property, with the strings 'true' and 'false' it comes to as the truths they
     *  spell: legend-engine keeps the strings in its SQL and reads its answer as the property's type. Any other string
     *  stays, and the type-checker refuses it. */
    static RelationalOperation truths(RelationalOperation op) {
        return switch (op) {
            case RelationalOperation.Literal lit -> "true".equals(lit.value()) ? new RelationalOperation.Literal(true)
                    : "false".equals(lit.value()) ? new RelationalOperation.Literal(false) : lit;
            case RelationalOperation.Group g -> new RelationalOperation.Group(truths(g.inner()));
            case RelationalOperation.JoinNavigation nav when nav.terminal() != null ->
                    new RelationalOperation.JoinNavigation(nav.databaseName(), nav.chain(), truths(nav.terminal()));
            case RelationalOperation.FunctionCall call -> {
                DynaFn fn = dyna(call);
                int size = call.args().size();
                if (!(fn == DynaFn.GROUP && size == 1 || fn == DynaFn.IF && size == 3
                        || fn == DynaFn.CASE && size >= 3 && size % 2 == 1)) {
                    yield call;
                }
                List<RelationalOperation> args = new java.util.ArrayList<>(call.args());
                for (int i = 0; i < size; i++) {
                    // what a choice answers: after each condition, and in the end
                    if (fn == DynaFn.IF ? i > 0 : i % 2 == 1 || i == size - 1) {
                        args.set(i, truths(args.get(i)));
                    }
                }
                yield new RelationalOperation.FunctionCall(call.name(), args);
            }
            default -> op;
        };
    }

    /** Whether {@code op} is the store's {@code sqlNull()}. */''')
p.save()
p=F('DeclaredCoercions')
i=p.s.index("    private static SetNode asDeclaredText(SetNode read) {"); k=p.s.rfind("    /**",0,i); j=p.s.index("\n    }\n",i)+7
print(p.s[k:j]); p.s=p.s[:k]+p.s[j:].lstrip('\n'); p.save()
p=F('UnionSynthesis')
p.r('''    static SetNode stackBody(ClassMapping operation, List<NamedSet> members, MappingLedger ledger) {''','''    static SetNode stackBody(BodyBuilder b, ClassMapping operation, List<NamedSet> members, MappingLedger ledger) {''')
p.r('''            SetNode call = SetNodes.exact(m.function(), List.of());
            out = out == null ? call : SetNodes.platform("concatenate", List.of(out, call));
''','''            SetNode call = b.function(m.function());
            out = out == null ? call : b.concatenate(out, call);
''')
p.r("    static SetNode synthUnion(ResolvedMapping md,","    static SetNode synthUnion(BodyBuilder b, ResolvedMapping md,")
p.r("        return stackBody(u, members, ledger);","        return stackBody(b, u, members, ledger);")
p.r("    static com.legend.model.FunctionBody synthInheritance(ResolvedMapping md,\n            ClassMapping.Inheritance ih,","    static com.legend.model.FunctionBody synthInheritance(BodyBuilder b, ResolvedMapping md,\n            ClassMapping.Inheritance ih,")
p.r("            return MappingNormalizer.synthRelational(md, (ClassMapping.Relational) sole.set(), ledger);","            return MappingNormalizer.synthRelational(b, md, (ClassMapping.Relational) sole.set(), ledger);")
p.r("NodeBody(stackBody(ih, members, ledger));","NodeBody(stackBody(b, ih, members, ledger));")
p.r("import com.legend.compiler.spec.SetNodes;\n","")
if "import com.legend.compiler.spec.BodyBuilder;" not in p.s:
    p.r("import com.legend.model.SetNode;\n","import com.legend.compiler.spec.BodyBuilder;\nimport com.legend.model.SetNode;\n")
p.save()
p=F('BoundDocument')
p.cut("    static SetNode instance(Shape shape, SetNode value) {","    /** The properties of {@code classFqn} read here;",'''    static SetNode instance(BodyBuilder b, Shape shape, SetNode value) {
        return made(b, shape, b.document(value));
    }

    private static SetNode made(BodyBuilder b, Shape shape, SetNode document) {
        List<BodyBuilder.Field> fields = new ArrayList<>(shape.keys().size());
        for (Key key : shape.keys()) {
            String name = key.property().name();
            fields.add(b.field(name, false, key.property(), () -> {
                SetNode at = b.call("get", document, b.text(name));
                return key.inner() != null ? made(b, key.inner(), at)
                        : b.to(at, java.util.Objects.requireNonNull(key.primitive()));
            }));
        }
        return b.instance(shape.className(), fields);
    }

''')
p.r("import com.legend.compiler.spec.SetNodes;\n","import com.legend.compiler.spec.BodyBuilder;\n")
p.r("import com.legend.builtin.Pure;\n",""); p.r("import com.legend.compiler.element.type.PlatformTypes;\n",""); p.r("import java.util.LinkedHashMap;\n",""); p.r("import java.util.Map;\n","")
p.save()
p=F('RelationReads')
p.cut("    SetNode.View over(SetNode row) {","    /** The reads of one row. {@code shown}",'''    BodyBuilder.View over(BodyBuilder b, SetNode row) {
        Map<String, SetNode> own = new LinkedHashMap<>();
        reads.forEach((property, read) -> own.put(property, over(b, row, read)));
        Map<String, BodyBuilder.View> ends = new LinkedHashMap<>();
        through.forEach((slot, columns) -> {
            SetNode beside = b.read(row, slot);
            Map<String, SetNode> leaves = new LinkedHashMap<>();
            columns.forEach((property, column) -> leaves.put(property, b.read(beside, column)));
            ends.put(slot, b.view(beside, leaves, Map.of()));
        });
        return b.view(row, own, ends);
    }

    private static SetNode over(BodyBuilder b, SetNode row, Read read) {
        return switch (read) {
            case Column column -> {
                SetNode value = b.read(row, column.name());
                yield column.one() ? b.one(value) : value;
            }
            case Expression bound -> b.written(bound.written(), Map.of("src", b.whole(row)));
            case Derived derived -> b.written(derived.body(), Map.of("this", derived.ofThis().over(b, row)));
        };
    }

''')
p.r("import com.legend.model.SetNode;\n","import com.legend.compiler.spec.BodyBuilder;\nimport com.legend.model.SetNode;\n")
p.save()
p=F('ResolvedAssociation')
p.r('''        SetNode.Pure over(SetNode firstRow, SetNode secondRow) {
            return SetNode.Pure.over(written, first, ofFirst.over(firstRow), second, ofSecond.over(secondRow));
        }''','''        SetNode over(BodyBuilder b, SetNode firstRow, SetNode secondRow) {
            Map<String, BodyBuilder.View> views = new LinkedHashMap<>();
            views.put(first, ofFirst.over(b, firstRow));
            views.put(second, ofSecond.over(b, secondRow));
            return b.written(written, views);
        }''')
p.r("import com.legend.model.SetNode;\n","import com.legend.compiler.spec.BodyBuilder;\nimport com.legend.model.SetNode;\n")
p.save()
p=F('ResolvedRelation')
p.r('''        com.legend.model.SetNode read() {
            return new com.legend.model.SetNode.Pure(java.util.Objects.requireNonNull(orGap().written));''','''        com.legend.model.SetNode read(com.legend.compiler.spec.BodyBuilder b) {
            return b.written(java.util.Objects.requireNonNull(orGap().written));''')
p.save()
p=F('ResolvedEnd')
p.r("    static @Nullable SetNode rows(ResolvedEnd end, LiftedViews views) {","    static @Nullable SetNode rows(BodyBuilder b, ResolvedEnd end, LiftedViews views) {")
p.r("relation.rows().read();","relation.rows().read(b);"); p.r("of.table().rows(views);","of.table().rows(b, views);")
p.r("import com.legend.model.SetNode;\n","import com.legend.compiler.spec.BodyBuilder;\nimport com.legend.model.SetNode;\n")
p.save()
p=F('M2mRouteGuards')
p.cut("    static com.legend.model.SetNode.Bound localField(","\n}\n",'''    static BodyBuilder.Field localField(BodyBuilder b,
            com.legend.model.ClassMapping.Pure.PropertyBinding pb,
            com.legend.model.@com.legend.base.Nullable ClassDefinition tgt,
            ResolvedMapping md, boolean collides) {
        if (tgt != null && collides) {
            return b.refused(pb.propertyName(), false, new com.legend.error.NotImplementedException(
                    "M2M local mapping property '+" + pb.propertyName()
                  + "' collides with a declared property of '"
                  + tgt.qualifiedName() + "' — locals are distinct (engine)"
                  + " and the shared binding table cannot hold both;"
                  + " mapping=" + md.qualifiedName()));
        }
        return b.field(pb.propertyName(), true, null, () -> b.written(pb.expression()));
    }''')
i=p.s.index("import "); p.s=p.s[:i]+"import com.legend.compiler.spec.BodyBuilder;\n"+p.s[i:]
p.save()
p=F('M2mTypings')
p.cut("        java.util.Map<String, com.legend.model.SetNode.View> views = new java.util.LinkedHashMap<>();","    /** The parameter a read of the local property",'''        java.util.Map<String, BodyBuilder.View> views = new java.util.LinkedHashMap<>();
        BodyBuilder b = new BodyBuilder();
        // a local property of a parameter's set is the parameter that stands for it; any other is the class's own
        byParam.forEach((name, set) -> {
            java.util.Map<String, com.legend.model.SetNode> reads = new java.util.LinkedHashMap<>();
            set.locals().keySet().forEach(local -> reads.put(local, b.parameter(localName(name, local))));
            views.put(name, b.whole(b.parameter(name), reads));
        });
        return b.program(parameters, views, lambda.body());
    }

''')
p.cut("            com.legend.model.SetNode.Row row = MappingNormalizer.relationRow();\n","    /** The property's declared multiplicity: a stored property's",'''            if (c.expr() != null || c.column() != null) {
                BodyBuilder b = new BodyBuilder();
                out.add(new com.legend.model.MappingExpansion.RelationTyping(c.property(), declared,
                        b.map(b.written(pipeline), MappingNormalizer.RELATION_ROW, row -> c.expr() != null
                                ? b.written(c.expr()) : b.read(row, java.util.Objects.requireNonNull(c.column()))),
                        ownRead));
            }
        }
    }

''')
i=p.s.index("import "); p.s=p.s[:i]+"import com.legend.compiler.spec.BodyBuilder;\n"+p.s[i:]
p.save()
