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
 *       of every set whose code the typer can refuse beyond its joins' conditions and its table's filter (a formula,
 *       an enumeration's decoding, a group's keys, a local or an embedded property, an M2M transform, a property of
 *       another kind than its value's), and of every association, written by the expansion's own synthesis from the
 *       mapping's record and never indexed; of every other set, its join chains' conditions from its table, each chain
 *       once ({@link #setCheck}, {@link #chainPieces}). Every user error typing every set's function found is found:
 *       the guard {@code MappingCodeInPlaceGuardTest} types, over lite's mapping corpora, the function of every set
 *       typed by its chains alone, and finds nothing more in it;</li>
 *   <li>a database filter's condition over its table's row, {@code tableReference(db, T)->filter(row | cond)}, in the
 *       relational language a set reads it in, translated by the expansion's own translator, used by a set or not
 *       (legend-engine refuses a filter that is not Boolean), unless a set whose function the check types reads it
 *       (typed there). A filter reading more than one table, a join or a view is typed where a set reads it.</li>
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
        Map<String, FunctionDefinition> out = new LinkedHashMap<>();
        Map<String, RuntimeException> walls = new LinkedHashMap<>();
        Set<String> read = new HashSet<>();
        for (MappingExpansion x : model.records()) {
            if (platform.test(x.mappingFqn())) {
                continue;
            }
            MappingExpansion.Checked checked = x.check();
            // a join chain several mappings' sets read from one table is one piece
            checked.functions().forEach(f -> out.putIfAbsent(f.qualifiedName(), f));
            read.addAll(checked.typedFilters());
            if (checked.failure() != null) {
                walls.put(x.mappingFqn(), checked.failure());
            }
        }
        // a filter a set the check types reads is typed in that set's function, where its error is found as it
        // always was; any other, once, in its store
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
                    out.putIfAbsent(f.qualifiedName(), f);
                }
            }
        });
        return new Pieces(List.copyOf(out.values()), walls);
    }

    /** How the check types a set. */
    enum SetCheck {
        /** Its function, as the expansion writes it: it holds code the typer can refuse beyond its joins' conditions
         *  and its table's filter. */
        FUNCTION,
        /** Its join chains' conditions alone, each chain from its table once ({@link #chainPieces}); its table's
         *  filter, in its store: nothing else it holds can the typer refuse. */
        CHAINS
    }

    /**
     * How the check types {@code cm}. An M2M set's transforms are the user's Pure, and a set of a relation function
     * reads that relation's columns by name: its function. A union's or an inheritance's function composes its members'
     * functions, each a set the check types on its own: its chains (it has none). A relational set: its chains, when
     * every property is a column of its own table read as a platform primitive, a class-typed property navigated to a
     * class no union or inheritance routes, a platform primitive read as a column at the end of a chain, or a column
     * of its own table decoded by an enumeration mapping of the property's own enumeration; and the set has at most its
     * table's own filter (a store filter reading that table alone), and no group, distinct, aggregation, source URL or
     * view for its table -- then its function reads each value converted to its property's type
     * ({@code DeclaredCoercions}), decodes it to its property's enumeration (comparisons in the relational language,
     * which compare by SQL's rule), or navigates to its property's class, each wrapped to its property's multiplicity
     * ({@code MappingNormalizer#buildNewInstanceToOne}), and the typer can refuse nothing in it but its joins'
     * conditions and its filter's, typed as the set types them (its chains written by the set's own emission, its
     * filter's condition over the same table). Else its function.
     */
    static SetCheck setCheck(ClassMapping cm, ResolvedMapping md, ModelBuilder model) {
        return switch (cm) {
            case ClassMapping.Pure p -> SetCheck.FUNCTION;
            case ClassMapping.RelationFunction f -> SetCheck.FUNCTION;
            case ClassMapping.Union u -> SetCheck.CHAINS;
            case ClassMapping.Inheritance i -> SetCheck.CHAINS;
            case ClassMapping.Relational r -> chainsAlone(r, md, model) ? SetCheck.CHAINS : SetCheck.FUNCTION;
        };
    }

    private static boolean chainsAlone(ClassMapping.Relational r, ResolvedMapping md, ModelBuilder model) {
        LegacyMappingDefinition.TableReference main = r.mainTable();
        if (main == null || r.distinct() || !r.groupBy().isEmpty() || r.aggregation() != null || r.sourceUrl() != null
                || view(main.database(), main.table(), model)) {
            return false;
        }
        String table = MappingNormalizer.canonicalTable(main.table());
        // a set the record accepted maps a class the model has
        com.legend.model.ClassDefinition owner = model.knowledge().hierarchyClass(r.className())
                .orElseThrow(() -> MissProbe.neverFired("MappingCodeInPlace#1"));
        if (r.filter() != null && !(r.filter() instanceof com.legend.model.FilterMapping.Direct d
                && tablesFilter(filterDb(d.filter(), main.database()), d.filter().name(), table, model))) {
            return false;
        }
        for (String routed : r.propertyTargetSets().values()) {
            if (!(md.set(routed) instanceof ClassMapping.Relational)) {
                return false;
            }
        }
        for (PropertyMapping pm : r.propertyMappings()) {
            boolean alone = switch (pm) {
                case PropertyMapping.Column c -> c.database().equals(main.database())
                        && MappingNormalizer.canonicalTable(c.table()).equals(table)
                        && platformPrimitive(owner, c.propertyName(), model);
                case PropertyMapping.Join j -> (j.targetSetId() == null
                                || md.set(j.targetSetId()) instanceof ClassMapping.Relational)
                        && unroutedClass(owner, j.propertyName(), md, model);
                case PropertyMapping.JoinTerminalColumn jtc -> jtc.terminalColumn()
                                instanceof RelationalOperation.ColumnRef
                        && jtc.enumMappingId() == null && !jtc.enumMapped()
                        && platformPrimitive(owner, jtc.propertyName(), model);
                case PropertyMapping.EnumeratedColumn e -> e.database().equals(main.database())
                        && MappingNormalizer.canonicalTable(e.table()).equals(table)
                        && decodesItsOwnEnumeration(e, owner, md, model);
                case PropertyMapping.EnumeratedExpression e -> false;
                case PropertyMapping.Expression e -> false;
                case PropertyMapping.Embedded e -> false;
                case PropertyMapping.InlineEmbedded e -> false;
                case PropertyMapping.OtherwiseEmbedded e -> false;
                case PropertyMapping.LocalProperty l -> false;
            };
            if (!alone) {
                return false;
            }
        }
        return true;
    }

    /** The pieces typing {@code r}'s join chains, each written as the set's function writes its hops from its table:
     *  the expansion's own first pass for the property ({@code JoinChainEmission#emitHopsForStructuralPm}: the same
     *  emission, translation and views), without the rest of the function. One per chain from a table, to a class
     *  for a navigation, named for them ({@code <db>$join$<table>@<join>>...}). */
    static List<FunctionDefinition> chainPieces(ClassMapping.Relational r, ResolvedMapping md, ModelBuilder model,
            MappingLedger ledger, Set<String> written) {
        LegacyMappingDefinition.TableReference main = java.util.Objects.requireNonNull(r.mainTable(), "main table");
        String table = MappingNormalizer.canonicalTable(main.table());
        List<FunctionDefinition> out = new ArrayList<>();
        for (PropertyMapping pm : r.propertyMappings()) {
            List<com.legend.model.JoinChainElement> joins;
            String to;
            switch (pm) {
                case PropertyMapping.Join j -> {
                    joins = j.joins();
                    to = j.targetSetId() != null ? j.targetSetId() : String.valueOf(propertyType(j.propertyName(),
                            r.className(), model));
                }
                case PropertyMapping.JoinTerminalColumn jtc -> {
                    joins = jtc.joins();
                    to = null;
                }
                default -> {
                    continue;
                }
            }
            String member = table + "@" + String.join(">", JoinChainEmission.joinPath(joins))
                    + (to == null ? "" : ">" + to);
            String name = SynthFqn.joinChain(main.database(), member);
            // one piece a chain from a table: the mapping's other sets reading it from there share it
            if (!written.add(name)) {
                continue;
            }
            Pipeline p = new Pipeline(Calls.platform("tableReference", List.of(
                    new PackageableElementPtr(main.database()), new CString(table))), ledger, md.views());
            JoinChainEmission.emitHopsForStructuralPm(p, pm, r.className(), main.database(), table,
                    new Variable("row"), model, md);
            out.add(new FunctionDefinition(name, List.of(), List.of(), List.of(),
                    new TypeExpression.NameRef("meta::pure::metamodel::type::Any"), Multiplicity.Concrete.ZERO_MANY,
                    List.of(p.expr), List.of(), List.of())
                    .withSynthesizedFrom(new FunctionDefinition.Synthesized(SynthHat.JOIN, main.database(), member)
                            .ofRelationalLanguage()));
        }
        return out;
    }

    /** The filter {@code d} points at, as {@code db.name}, its database the set's own when it names none. */
    static String filterKey(com.legend.model.FilterPointer pointer, String setDb) {
        return filterDb(pointer, setDb) + "." + pointer.name();
    }

    private static String filterDb(com.legend.model.FilterPointer pointer, String setDb) {
        return switch (pointer) {
            case com.legend.model.FilterPointer.Cross c -> c.db();
            case com.legend.model.FilterPointer.Local l -> setDb;
        };
    }

    /** Whether {@code db}'s filter {@code name} reads {@code table} alone, by columns (its store piece types it). */
    private static boolean tablesFilter(String db, String name, String table, ModelBuilder model) {
        // a filter a set reads the record found (MappingReferences refuses a direct ~filter the database lacks)
        DatabaseDefinition.FilterDefinition fd = model.findFilter(db, name)
                .orElseThrow(() -> MissProbe.neverFired("MappingCodeInPlace#2"));
        Set<String> tables = new HashSet<>();
        return columnsOnly(fd.condition(), tables) && tables.size() == 1
                && MappingNormalizer.canonicalTable(tables.iterator().next()).equals(table);
    }

    /** Whether {@code e}'s decode, through the enumeration mapping the expansion resolves for it, yields the
     *  enumeration its property is declared ({@code MappingNormalizer#enumDecode}). */
    private static boolean decodesItsOwnEnumeration(PropertyMapping.EnumeratedColumn e,
            com.legend.model.ClassDefinition owner, ResolvedMapping md, ModelBuilder model) {
        MappingNormalizer.EnumDecode decode = MappingNormalizer.enumDecode(e.propertyName(), e.enumMappingId(), md,
                owner.qualifiedName(), model);
        String declared = model.knowledge().propertyType(owner, e.propertyName()) instanceof TypeExpression.NameRef nr
                ? nr.name() : null;
        return decode.mapping() != null && declared != null && decode.mapping().enumName().equals(declared);
    }

    /** {@code owner}'s {@code property}'s declared type's name, or null. */
    private static @com.legend.base.Nullable String propertyType(String property, String owner, ModelBuilder model) {
        com.legend.model.ClassDefinition oc = model.knowledge().hierarchyClass(owner)
                .orElseThrow(() -> MissProbe.neverFired("MappingCodeInPlace#3"));
        return model.knowledge().propertyType(oc, property) instanceof TypeExpression.NameRef nr ? nr.name() : null;
    }

    private static boolean view(String db, String table, ModelBuilder model) {
        return model.findView(db, MappingNormalizer.canonicalTable(table)).isPresent();
    }

    /** Whether {@code owner}'s {@code property} is declared a class (not an enumeration) that no union and no
     *  inheritance of the mapping routes. */
    private static boolean unroutedClass(com.legend.model.ClassDefinition owner, String property, ResolvedMapping md,
            ModelBuilder model) {
        TypeExpression type = model.knowledge().propertyType(owner, property);
        if (!(type instanceof TypeExpression.NameRef nr)
                || model.knowledge().hierarchyClass(nr.name()).isEmpty()
                || nr.name().equals(com.legend.compiler.spec.InferenceKernel.ENUM_METACLASS_FQN)) {
            return false;
        }
        return md.unionOf(nr.name()) == null && md.inheritanceOf(nr.name()) == null;
    }

    /** Whether {@code owner}'s {@code property} is declared a platform primitive (not a class, an enumeration or a
     *  primitive the user declared), as the expansion reads it. */
    private static boolean platformPrimitive(com.legend.model.ClassDefinition owner, String property,
            ModelBuilder model) {
        String kind = DeclaredCoercions.declaredPlatformKind(property, owner.qualifiedName(), model);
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
