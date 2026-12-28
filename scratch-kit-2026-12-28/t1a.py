def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
T='core/src/test/java/com/legend/'
sub(T+'integration/JsonMappingIntegrationTest.java',[
('assertThrows(com.legend.error.MappingResolutionException.class,','assertThrows(com.legend.error.NotImplementedException.class,',2),
])
sub(T+'normalizer/EngineArrayRulesTest.java',[
('import com.legend.error.MappingResolutionException;\nimport com.legend.error.ModelException;\n','import com.legend.error.ModelException;\nimport com.legend.error.NotImplementedException;\n'),
('private static MappingResolutionException gapAtTheQuery','private static NotImplementedException gapAtTheQuery'),
('return assertThrows(MappingResolutionException.class','return assertThrows(NotImplementedException.class'),
('        MappingResolutionException gap','        NotImplementedException gap',2),
])
sub(T+'integration/LegendLiteGapTest.java',[
('''    /** A gap of lite's in a mapping is no model error (the normalizer on demand, 2026-12-16; register row S1): the
     *  model compiles, as legend-engine compiles it, and the class is refused when a query needs it, naming the
     *  gap. */
    private void refusedWhenUsed(String label, String fragment, String src, String mapping, String classFqn) {
        assertNull(reject(src), label + " is a gap of lite's, never a model error: the model compiles");
        String poison = com.legend.Compiler.compileModel(src).mappingPoison(mapping, classFqn).map(com.legend.model.Withheld::reason).orElse(null);
        assertNotNull(poison, label + " is realized now — the gap has CLOSED. Remove it from "
                + "this test and from the exclusion that skips it.");
        assertTrue(poison.contains(fragment),
                label + " is still refused but with a different message, so the reason for the "
                        + "exclusion may have changed: " + poison);
    }
''','''    /** A gap of lite's in a line of {@code demo::Tgt}'s set is no model error (register row S1): the model compiles,
     *  as legend-engine compiles it, and a query that reads the line's {@code property} is refused, naming the gap;
     *  one that reads the set's others answers. */
    private void refusedWhereRead(String label, String fragment, String src, String property) {
        assertEquals(List.of(), com.legend.Compiler.compileErrors(src),
                label + " is a gap of lite's, never a model error: the model compiles");
        var ctx = com.legend.Compiler.compileModel(src + """
                ###Runtime
                Runtime demo::R
                {
                  mappings: [demo::M];
                  connections: [ ModelStore: [ j: #{ JsonModelConnection { class: demo::Src;
                    url: 'data:application/json,[{"k":"a","parts":["x"]}]'; } }# ] ];
                }
                """);
        java.util.function.Consumer<String> fetch = read -> com.legend.Compiler.query(ctx, "|demo::Tgt.all()->graphFetch("
                + "#{demo::Tgt{" + read + "}}#)->serialize(#{demo::Tgt{" + read + "}}#)->from(demo::M, demo::R)")
                .plan("demo::R");
        fetch.accept("k");
        Throwable refused = assertThrows(Throwable.class, () -> fetch.accept(property), label + " is realized now — "
                + "the gap has CLOSED. Remove it from this test and from the exclusion that skips it.");
        assertTrue(refused.getMessage().contains("property '" + property + "' of 'demo::Tgt' is not supported")
                        && refused.getMessage().contains(fragment),
                label + " is still refused but with a different message, so the reason for the "
                        + "exclusion may have changed: " + refused);
    }
'''),
('    @DisplayName("an M2M explosion (prop*:) compiles, and its class is refused when used")\n','    @DisplayName("an M2M explosion (prop*:) compiles, and its property is refused where read")\n'),
('        refusedWhenUsed("an M2M explosion", "M2M explosion", """\n','        refusedWhereRead("an M2M explosion", "M2M explosion", """\n'),
('''part*: $src.parts } )
                """, "demo::M", "demo::Tgt");''','''part*: $src.parts } )
                """, "part");'''),
('    @DisplayName("an M2M local property colliding with a declared one compiles, and its class is refused when used")\n','    @DisplayName("an M2M local property colliding with a declared one compiles, and the property is refused where read")\n'),
('        refusedWhenUsed("a colliding local mapping property", "local mapping property", """\n','        refusedWhereRead("a colliding local mapping property", "local mapping property", """\n'),
('''+localTag: String[0..1]: 'from-m2m' } )
                """, "demo::M", "demo::Tgt");''','''+localTag: String[0..1]: 'from-m2m' } )
                """, "localTag");'''),
])
sub(T+'normalizer/SetWalkTest.java',[
('''        RuntimeException refused = assertThrows(RuntimeException.class, () -> sql(model));
        assertTrue(refused.getMessage().contains("returns to set 'p'"), refused::toString);
    }
''','''        sql(model, "n: x|$x.n");
        RuntimeException refused = assertThrows(RuntimeException.class, () -> sql(model, "n: x|$x.p.n"));
        assertTrue(refused.getMessage().contains("returns to set 'p'"), refused::toString);
    }
'''),
])
