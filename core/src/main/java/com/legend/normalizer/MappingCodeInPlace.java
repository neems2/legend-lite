package com.legend.normalizer;

import com.legend.builtin.DynaFn;
import com.legend.compiler.BareNames;
import com.legend.compiler.ModelBuilder;
import com.legend.compiler.SynthFqn;
import com.legend.compiler.spec.Calls;
import com.legend.error.LegendCompileException;
import com.legend.error.NotImplementedException;
import com.legend.model.ClassMapping;
import com.legend.model.DatabaseDefinition;
import com.legend.model.FunctionDefinition;
import com.legend.model.LegacyMappingDefinition;
import com.legend.model.MappingExpansion;
import com.legend.model.PropertyMapping;
import com.legend.model.RelationalOperation;
import com.legend.model.SynthHat;
import com.legend.protocol.Multiplicity;
import com.legend.protocol.TypeExpression;
import com.legend.protocol.spec.CString;
import com.legend.protocol.spec.LambdaFunction;
import com.legend.protocol.spec.PackageableElementPtr;
import com.legend.protocol.spec.ValueSpecification;
import com.legend.protocol.spec.Variable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * THE CHECK IN PLACE's pieces (the normalizer on demand, step 2: {@code docs/designs/2026-12-16-normalizer-on-demand.md},
 * amended 2026-12-17): the code a legacy mapping or a store carries, each piece a function no index holds, for the
 * compile check to type where the code is written. The compile check writes no mapping function; it types:
 * <ul>
 *   <li>an M2M set's class function, and a relational set's with a formula (an {@code Expression} or
 *       {@code EnumeratedExpression} property mapping), as the mapping's expansion writes them: from a run of the
 *       expansion that indexes nothing ({@link MappingExpansion#expand}, a function of the model alone), or the
 *       functions an earlier lookup already indexed;</li>
 *   <li>a database filter's condition over its table's row, {@code tableReference(db, T)->filter(row | cond)}, in
 *       the relational language a set reads it in, translated by the expansion's own translator.</li>
 * </ul>
 * A relational set whose formula calls a function nothing defines (no engine dyna function, no native, no function
 * of the model) is not a piece: it may be one legend-engine has and lite lacks, so a query using it is refused, as a
 * gap is (register: relational-mapping-type-at-compile). A set its expansion refuses (a gap) has no function, and is
 * refused when a query needs it. A filter reading more than one table, a join or a view is typed where a set reads
 * it, when a query plans the set.
 */
public final class MappingCodeInPlace {

    private MappingCodeInPlace() {
    }

    /** The pieces, and what a mapping's expansion raised while the pieces were built, by its mapping (the compile
     *  route reports it as the mapping's failure, as it reported an expansion's before). */
    public record Pieces(List<FunctionDefinition> functions, Map<String, RuntimeException> walls) {
        public Pieces {
            functions = List.copyOf(functions);
            walls = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(walls));
        }
    }

    /** Every piece of {@code model}, mappings in ingest order, then every database's filters. */
    public static Pieces of(ModelBuilder model) {
        List<FunctionDefinition> out = new ArrayList<>();
        Map<String, RuntimeException> walls = new LinkedHashMap<>();
        Map<String, MappingExpansion> waiting = new HashMap<>();
        model.waitingExpansions().forEach(x -> waiting.put(x.mappingFqn(), x));
        Set<String> modelFunctions = new HashSet<>();
        model.functionsSoFar().forEach(f -> modelFunctions.add(f.qualifiedName()));
        model.legacyMappings().forEach(md -> {
            List<ClassMapping> typed = setsToType(md, model, modelFunctions);
            if (typed.isEmpty()) {
                return;
            }
            List<FunctionDefinition> functions = functionsOf(md.qualifiedName(), waiting, model, walls);
            if (functions == null) {
                return;
            }
            Map<String, FunctionDefinition> byName = new HashMap<>();
            functions.forEach(f -> byName.put(f.qualifiedName(), f));
            Map<String, Integer> setsPerClass = new HashMap<>();
            md.classMappings().forEach(cm -> setsPerClass.merge(cm.className(), 1, Integer::sum));
            for (ClassMapping cm : typed) {
                FunctionDefinition f = byName.get(SynthFqn.mappingClassSet(md.qualifiedName(), cm.className(),
                        ResolvedMapping.idOf(cm)));
                if (f == null && setsPerClass.getOrDefault(cm.className(), 0) == 1) {
                    f = byName.get(SynthFqn.mappingClass(md.qualifiedName(), cm.className()));
                }
                // none: the expansion refused the set (a gap), refused when a query needs it
                if (f != null) {
                    out.add(f);
                }
            }
        });
        model.databases().forEach(db -> {
            for (DatabaseDefinition.FilterDefinition fd : db.filters()) {
                FunctionDefinition f = filterPiece(db.qualifiedName(), fd, model);
                if (f != null) {
                    out.add(f);
                }
            }
        });
        return new Pieces(out, walls);
    }

    /** The sets of {@code md} whose code the compile check types: an M2M set with a {@code ~src} (one without has no
     *  source to type against, a gap of the expansion's); a relational set with a formula none of whose calls is to a
     *  function nothing defines, or with a property mapped to what its kind cannot hold (a class-typed property to a
     *  column, a primitive one to a join with no column at its end: the user's ruling of 2026-12-17, register
     *  relational-mapping-type-at-compile; the typer's verdict, in its words, on the compile route alone). */
    private static List<ClassMapping> setsToType(LegacyMappingDefinition md, ModelBuilder model,
            Set<String> modelFunctions) {
        List<ClassMapping> out = new ArrayList<>();
        for (ClassMapping cm : md.classMappings()) {
            switch (cm) {
                case ClassMapping.Pure p -> {
                    if (p.sourceClass() != null) {
                        out.add(cm);
                    }
                }
                case ClassMapping.Relational r -> {
                    List<RelationalOperation> formulas = new ArrayList<>();
                    collectFormulas(r.propertyMappings(), formulas);
                    boolean formulasTyped = !formulas.isEmpty()
                            && formulas.stream().noneMatch(op -> callsUnknownFunction(op, modelFunctions));
                    if (formulasTyped || mapsAKindItCannotHold(r.propertyMappings(), r.className(), model)) {
                        out.add(cm);
                    }
                }
                default -> {
                }
            }
        }
        return out;
    }

    /** The formulas among {@code pms}, an embedded block's own included. */
    private static void collectFormulas(List<PropertyMapping> pms, List<RelationalOperation> out) {
        for (PropertyMapping pm : pms) {
            switch (pm) {
                case PropertyMapping.Expression e -> out.add(e.expression());
                case PropertyMapping.EnumeratedExpression e -> out.add(e.expression());
                case PropertyMapping.Embedded e -> collectFormulas(e.propertyMappings(), out);
                case PropertyMapping.OtherwiseEmbedded e -> collectFormulas(e.embedded(), out);
                default -> {
                }
            }
        }
    }

    /** Whether a property of {@code pms} is mapped to what its kind cannot hold: a class-typed one to a column, a
     *  primitive or enumeration one to a join with no column at its end; an embedded block's own, under its
     *  property's class. Kinds as the typer classifies them (TypeClassifier.findType: the m3 Enum metaclass in a value
     *  position is an enumeration's value, never a class, as the platform's own system-table mappings read it). */
    static boolean mapsAKindItCannotHold(List<PropertyMapping> pms, String owner, ModelBuilder model) {
        com.legend.model.ClassDefinition oc = MissProbe.knownMiss(model.knowledge().hierarchyClass(owner));
        if (oc == null) {
            return false;
        }
        for (PropertyMapping pm : pms) {
            if (!(model.knowledge().propertyType(oc, pm.propertyName()) instanceof TypeExpression.NameRef nr)) {
                continue;
            }
            boolean classTyped = model.knowledge().hierarchyClass(nr.name()).isPresent()
                    && !nr.name().equals(com.legend.compiler.spec.InferenceKernel.ENUM_METACLASS_FQN);
            boolean cannotHold = switch (pm) {
                case PropertyMapping.Column c -> classTyped;
                case PropertyMapping.Join j -> !classTyped;
                case PropertyMapping.Embedded e -> classTyped
                        && mapsAKindItCannotHold(e.propertyMappings(), nr.name(), model);
                default -> false;
            };
            if (cannotHold) {
                return true;
            }
        }
        return false;
    }

    /** Whether {@code op} calls a function nothing defines, as the typer finds none: no engine dyna function of the
     *  name (the translator's {@link DynaFn} registry), no native at any of the name's tiers, no function of the
     *  model so named. */
    static boolean callsUnknownFunction(RelationalOperation op, Set<String> modelFunctions) {
        return switch (op) {
            case RelationalOperation.FunctionCall fc -> (DynaFn.of(fc.name()).isEmpty()
                    && BareNames.catalogTiered(fc.name()).stream().allMatch(tier -> tier.getValue().isEmpty())
                    && !modelFunctions.contains(fc.name()))
                    || fc.args().stream().anyMatch(a -> callsUnknownFunction(a, modelFunctions));
            case RelationalOperation.Comparison c -> callsUnknownFunction(c.left(), modelFunctions)
                    || callsUnknownFunction(c.right(), modelFunctions);
            case RelationalOperation.BooleanOp b -> callsUnknownFunction(b.left(), modelFunctions)
                    || callsUnknownFunction(b.right(), modelFunctions);
            case RelationalOperation.IsNull n -> callsUnknownFunction(n.operand(), modelFunctions);
            case RelationalOperation.IsNotNull n -> callsUnknownFunction(n.operand(), modelFunctions);
            case RelationalOperation.Group g -> callsUnknownFunction(g.inner(), modelFunctions);
            case RelationalOperation.ArrayLiteral a -> a.elements().stream()
                    .anyMatch(e -> callsUnknownFunction(e, modelFunctions));
            case RelationalOperation.Lambda l -> callsUnknownFunction(l.body(), modelFunctions);
            case RelationalOperation.JoinNavigation j -> j.terminal() != null
                    && callsUnknownFunction(j.terminal(), modelFunctions);
            default -> false;
        };
    }

    /** {@code mappingFqn}'s functions as its expansion writes them: from a run that indexes nothing while it waits,
     *  else those an earlier lookup indexed; null where its expansion refused it whole (a gap) or raised (a wall). */
    private static @com.legend.base.Nullable List<FunctionDefinition> functionsOf(String mappingFqn,
            Map<String, MappingExpansion> waiting, ModelBuilder model, Map<String, RuntimeException> walls) {
        MappingExpansion x = waiting.get(mappingFqn);
        if (x == null) {
            List<FunctionDefinition> indexed = new ArrayList<>();
            model.functionsSoFar().forEach(f -> {
                if (f instanceof FunctionDefinition fd && fd.synthesizedFrom() != null
                        && fd.synthesizedFrom().hat() == SynthHat.CLASS
                        && fd.synthesizedFrom().ownerFqn().equals(mappingFqn)) {
                    indexed.add(fd);
                }
            });
            return indexed;
        }
        try {
            return x.expand().functions();
        } catch (NotImplementedException gap) {
            // a gap of lite's: the mapping is refused when a query needs it, and fails no compile
            return null;
        } catch (LegendCompileException e) {
            walls.put(mappingFqn, e);
            return null;
        }
    }

    /** {@code fd}'s condition over its table's row, {@code tableReference(db, T)->filter(row | cond)}, where it reads
     *  one table of {@code db}'s own, by columns alone; null otherwise (a join, a view, more than one table: typed
     *  where a set reads it). */
    private static @com.legend.base.Nullable FunctionDefinition filterPiece(String dbFqn,
            DatabaseDefinition.FilterDefinition fd, ModelBuilder model) {
        Set<String> tables = new HashSet<>();
        if (!columnsOnly(fd.condition(), tables) || tables.size() != 1) {
            return null;
        }
        String table = MappingNormalizer.canonicalTable(tables.iterator().next());
        if (model.knowledge().table(dbFqn, table).isEmpty() || model.findView(dbFqn, table).isPresent()) {
            return null;
        }
        Variable row = new Variable("row");
        Map<String, ValueSpecification> scope = new LinkedHashMap<>();
        scope.put(tables.iterator().next(), row);
        ValueSpecification cond = RelOpTranslator.translate(fd.condition(), scope, null, row,
                RelOpTranslator.PipelineView.NONE);
        ValueSpecification body = Calls.platform("filter", List.of(
                Calls.platform("tableReference", List.of(new PackageableElementPtr(dbFqn), new CString(table))),
                new LambdaFunction(List.of(row), List.of(cond))));
        return new FunctionDefinition(SynthFqn.filter(dbFqn, fd.name()), List.of(), List.of(), List.of(),
                new TypeExpression.NameRef("meta::pure::metamodel::type::Any"), Multiplicity.Concrete.ZERO_MANY,
                List.of(body), List.of(), List.of())
                .withSynthesizedFrom(new FunctionDefinition.Synthesized(SynthHat.FILTER, dbFqn, fd.name())
                        .ofRelationalLanguage());
    }

    /** Whether {@code op} reads columns by name alone (no join, no {@code {target}}, no lambda), each table it reads
     *  added to {@code tables}. */
    private static boolean columnsOnly(RelationalOperation op, Set<String> tables) {
        return switch (op) {
            case RelationalOperation.ColumnRef c -> {
                tables.add(c.table());
                yield true;
            }
            case RelationalOperation.Literal l -> true;
            case RelationalOperation.FunctionCall fc -> fc.args().stream().allMatch(a -> columnsOnly(a, tables));
            case RelationalOperation.Comparison c -> columnsOnly(c.left(), tables) && columnsOnly(c.right(), tables);
            case RelationalOperation.BooleanOp b -> columnsOnly(b.left(), tables) && columnsOnly(b.right(), tables);
            case RelationalOperation.IsNull n -> columnsOnly(n.operand(), tables);
            case RelationalOperation.IsNotNull n -> columnsOnly(n.operand(), tables);
            case RelationalOperation.Group g -> columnsOnly(g.inner(), tables);
            case RelationalOperation.ArrayLiteral a -> a.elements().stream().allMatch(e -> columnsOnly(e, tables));
            default -> false;
        };
    }
}
