p='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/test/java/com/legend/ArchitectureTest.java'
s=open(p,encoding='utf-8').read()
a='''            "com.legend.normalizer.DeclaredCoercions", "com.legend.normalizer.MilestoningFacts",
            "com.legend.normalizer.Pipeline");
'''
assert s.count(a)==1
s=s.replace(a,'''            "com.legend.normalizer.DeclaredCoercions", "com.legend.normalizer.MilestoningFacts",
            "com.legend.normalizer.Pipeline", "com.legend.compiler.spec.BodyBuilder");
''')
a='''    /** The model's index: what finds an element, a table, a join, a property or a set by its name. */
'''
assert s.count(a)==1
s=s.replace(a,'''    /** The kinds of node a generated function's body is made of, and what makes one. */
    private static final com.tngtech.archunit.base.DescribedPredicate<com.tngtech.archunit.core.domain.JavaClass>
            NODE_KINDS = com.tngtech.archunit.base.DescribedPredicate.describe("are a kind of set node",
                    c -> c.getName().startsWith("com.legend.model.SetNode$")
                            || c.getName().startsWith("com.legend.model.SetBody$")
                            || c.getName().equals("com.legend.compiler.spec.SetNodes"));

    /**
     * <strong>The writing of a mapping's functions never looks inside what it wrote</strong> (2026-12-27, the mapping
     * compile's plan, item 2.1b: docs/designs/2026-12-23-mapping-compile.md, section 3). A body is written by {@code
     * BodyBuilder}'s operations, each of which answers a node; what writes hands that on. So no class of the normalizer
     * or of the resolver names a kind of node or asks a node or a set's body anything: what the operations answer can
     * become a typed node with no change to what writes. The number is zero and stays zero.
     */
    @Test
    void theWritingOfAMappingNeverLooksInsideWhatItWrote() {
        for (String kind : java.util.List.of("com.legend.model.SetNode$Call", "com.legend.model.SetBody$Line",
                "com.legend.compiler.spec.SetNodes")) {
            org.junit.jupiter.api.Assertions.assertTrue(NODE_KINDS.test(CORE_PROD_CLASSES.get(kind)), kind);
        }
        noClasses().that().resideInAnyPackage("com.legend.normalizer..", "com.legend.resolver..")
                .should().dependOnClassesThat(NODE_KINDS)
                .orShould().callMethodWhere(com.tngtech.archunit.base.DescribedPredicate.describe(
                        "asks a node or a set's body", call -> java.util.Set.of("com.legend.model.SetNode",
                                "com.legend.model.SetBody").contains(call.getTargetOwner().getName())))
                .because("a mapping's functions are written by BodyBuilder's operations, and what these answer is"
                        + " handed on, never read")
                .check(CORE_PROD_CLASSES);
    }

    /** The model's index: what finds an element, a table, a join, a property or a set by its name. */
''')
open(p,'w',encoding='utf-8').write(s)
