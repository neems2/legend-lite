package com.legend.normalizer;

import com.legend.compiler.ModelBuilder;
import com.legend.compiler.SynthFqn;
import com.legend.compiler.spec.Calls;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * THE CHECK IN PLACE (the normalizer on demand, step 2b: {@code docs/designs/2026-12-16-normalizer-on-demand.md},
 * amended 2026-12-17): the code the model's mappings and stores carry, for the compile route to type, each piece a
 * function no index holds. The compile route expands no mapping. It types:
 * <ul>
 *   <li>each mapping's code as its expansion writes it for the check ({@link MappingExpansion#check}): the function
 *       of every set whose code the typer can refuse ({@link #carriesCode}) and of every association, written by the
 *       expansion's own synthesis from the mapping's record and never indexed. Every user error a set's function
 *       types is found: the code it holds the typer can refuse (a formula, a join's condition, a store filter's, an
 *       enumeration's decoding, a group's keys, a local or an embedded property, an M2M transform) makes the set one
 *       this types, and a set left out holds none (every property a column of its own table, read as a platform
 *       primitive: the expansion converts the column to the property's type, and the guard
 *       {@code MappingCodeInPlaceGuardTest} types every set left out of lite's mapping corpora);</li>
 *   <li>a database filter's condition over its table's row, {@code tableReference(db, T)->filter(row | cond)}, in the
 *       relational language a set reads it in, translated by the expansion's own translator, used by a set or not
 *       (legend-engine refuses a filter that is not Boolean). A filter reading more than one table, a join or a view
 *       is typed where a set reads it.</li>
 * </ul>
 * A property's value the typer refuses is left in its set's function in its place, refused when a query reads it
 * ({@code typed.TypedRefusal}); the compile route reports it, but a call to a function nothing defines, which may be
 * one lite lacks (register relational-mapping-type-at-compile). What lite cannot expand or translate yet is no piece:
 * a gap, refused when a query needs it. The platform's own mappings and stores (the boot layer's) are typed once by
 * the census, never as a module's.
 */
public final class MappingCodeInPlace {

    private MappingCodeInPlace() {
    }

    /** The pieces, and the model error a mapping's expansion raised writing them, by its mapping (the compile route
     *  reports it as the mapping's failure, as it reported an expansion's). */
    public record Pieces(List<FunctionDefinition> functions, Map<String, RuntimeException> walls) {
        public Pieces {
            functions = List.copyOf(functions);
            walls = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(walls));
        }
    }

    /** Every piece of {@code model}'s own mappings, in element order, then of its own databases' filters; the
     *  elements {@code platform} names are the boot layer's, never the module's. */
    public static Pieces of(ModelBuilder model, java.util.function.Predicate<String> platform) {
        List<FunctionDefinition> out = new ArrayList<>();
        Map<String, RuntimeException> walls = new LinkedHashMap<>();
        for (MappingExpansion x : model.records()) {
            if (platform.test(x.mappingFqn())) {
                continue;
            }
            MappingExpansion.Checked checked = x.check();
            out.addAll(checked.functions());
            if (checked.failure() != null) {
                walls.put(x.mappingFqn(), checked.failure());
            }
        }
        // a filter a set reads is typed in that set's function, where its error is found as it always was; one no
        // set reads, in its store
        Set<String> read = filtersSetsRead(model);
        model.databases().forEach(db -> {
            if (platform.test(db.qualifiedName())) {
                return;
            }
            for (DatabaseDefinition.FilterDefinition fd : db.filters()) {
                if (read.contains(db.qualifiedName() + "." + fd.name())) {
                    continue;
                }
                FunctionDefinition f = filterPiece(db.qualifiedName(), fd, model);
                if (f != null) {
                    out.add(f);
                }
            }
        });
        return new Pieces(out, walls);
    }

    /** The filters the model's relational sets read, as {@code db.name}: a set's {@code ~filter}'s, directly or at
     *  the end of a join chain; a filter named without its database, in each database the set may mean. */
    private static Set<String> filtersSetsRead(ModelBuilder model) {
        Set<String> out = new HashSet<>();
        model.legacyMappings().forEach(md -> {
            for (ClassMapping cm : md.classMappings()) {
                if (!(cm instanceof ClassMapping.Relational r) || r.filter() == null) {
                    continue;
                }
                List<String> databases = new ArrayList<>();
                if (r.mainTable() != null) {
                    databases.add(r.mainTable().database());
                }
                com.legend.model.FilterPointer pointer = switch (r.filter()) {
                    case com.legend.model.FilterMapping.Direct d -> d.filter();
                    case com.legend.model.FilterMapping.JoinMediated j -> {
                        if (j.sourceDb() != null) {
                            databases.add(j.sourceDb());
                        }
                        j.joins().forEach(hop -> {
                            if (hop.databaseName() != null) {
                                databases.add(hop.databaseName());
                            }
                        });
                        yield j.filter();
                    }
                };
                switch (pointer) {
                    case com.legend.model.FilterPointer.Cross c -> out.add(c.db() + "." + c.name());
                    case com.legend.model.FilterPointer.Local l -> databases.forEach(db -> out.add(db + "." + l.name()));
                }
            }
        });
        return out;
    }

    /**
     * Whether {@code cm}'s function holds code the typer can refuse, the check types it. An M2M set's transforms are
     * the user's Pure, and a set of a relation function reads that relation's columns by name: always. A union's or
     * an inheritance's function composes its members' functions, each a set the check types or leaves out on its own:
     * never. A relational set: unless every property is a column of its own table (no view) read as a platform
     * primitive, and the set has no filter, group, distinct, aggregation, source URL or routing to another set --
     * then its function reads each column converted to its property's type ({@code DeclaredCoercions}) and holds
     * nothing the typer can refuse.
     */
    static boolean carriesCode(ClassMapping cm, ModelBuilder model) {
        return switch (cm) {
            case ClassMapping.Pure p -> true;
            case ClassMapping.RelationFunction f -> true;
            case ClassMapping.Union u -> false;
            case ClassMapping.Inheritance i -> false;
            case ClassMapping.Relational r -> !columnsAlone(r, model);
        };
    }

    private static boolean columnsAlone(ClassMapping.Relational r, ModelBuilder model) {
        LegacyMappingDefinition.TableReference main = r.mainTable();
        if (main == null || r.filter() != null || r.distinct() || !r.groupBy().isEmpty() || r.aggregation() != null
                || r.sourceUrl() != null || !r.propertyTargetSets().isEmpty()
                || model.findView(main.database(), MappingNormalizer.canonicalTable(main.table())).isPresent()) {
            return false;
        }
        String table = MappingNormalizer.canonicalTable(main.table());
        for (PropertyMapping pm : r.propertyMappings()) {
            boolean column = switch (pm) {
                case PropertyMapping.Column c -> c.database().equals(main.database())
                        && MappingNormalizer.canonicalTable(c.table()).equals(table)
                        && platformPrimitive(c.propertyName(), r.className(), model);
                case PropertyMapping.EnumeratedColumn e -> false;
                case PropertyMapping.EnumeratedExpression e -> false;
                case PropertyMapping.Join j -> false;
                case PropertyMapping.JoinTerminalColumn j -> false;
                case PropertyMapping.Expression e -> false;
                case PropertyMapping.Embedded e -> false;
                case PropertyMapping.InlineEmbedded e -> false;
                case PropertyMapping.OtherwiseEmbedded e -> false;
                case PropertyMapping.LocalProperty l -> false;
            };
            if (!column) {
                return false;
            }
        }
        return true;
    }

    /** Whether {@code owner}'s {@code property} is declared a platform primitive (not a class, an enumeration or a
     *  primitive the user declared), as the expansion reads it. */
    private static boolean platformPrimitive(String property, String owner, ModelBuilder model) {
        String kind = DeclaredCoercions.declaredPlatformKind(property, owner, model);
        return kind != null && MappingNormalizer.PRIMITIVE_TYPE_NAMES.contains(kind);
    }

    /** {@code fd}'s condition over its table's row, {@code tableReference(db, T)->filter(row | cond)}, where it reads
     *  one table of {@code db}'s own, by columns alone; null otherwise (a join, a view, more than one table: typed
     *  where a set reads it), and where lite cannot translate it yet (a gap, refused where a set's query needs it). */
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
        ValueSpecification cond;
        try {
            cond = RelOpTranslator.translate(fd.condition(), scope, null, row, RelOpTranslator.PipelineView.NONE);
        } catch (NotImplementedException gap) {
            // a dyna function lite cannot translate yet: refused where a set's query needs the filter
            return null;
        }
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
