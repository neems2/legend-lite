// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.base.Nullable;
import com.legend.compiler.spec.BodyBuilder;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.model.ClassMapping;
import com.legend.model.ComparisonOp;
import com.legend.model.DatabaseDefinition;
import com.legend.model.LegacyMappingDefinition;
import com.legend.model.LogicalOp;
import com.legend.model.RelationalOperation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A join whose condition explodes a list that a document holds ({@code explodeSemiStructured}). It joins a row of the
 * table that holds the document (the holder), an item of the list and a row of the other table, where the condition
 * holds of the three. The holder's rows, each once for each item, are its rows exploded; the condition is one between
 * those and the other table's rows, the item a column. A hop from the other table lands on the exploded rows by that
 * condition. A hop from the holder lands, by the holder's key, on the other table's rows that the exploded rows join:
 * an item that joins no row brings none, and a row that no item joins stays, alone, as legend-engine joins them.
 */
final class ExplodedJoin {

    static final String FUNCTION = "explodeSemiStructured";

    private final String name;
    /** Each list exploded, one that an item holds after the list the item is of. */
    private final List<RelationalOperation.FunctionCall> lists;
    /** The column of the exploded rows that each list's item is under. */
    private final List<String> items;
    /** The column that each item's place in its list is under: with the holder's key, what tells one exploded row
     *  from another, where a list names an item twice. */
    private final List<String> places;
    private final RelationalOperation.ColumnRef document;
    private final StoreRelation holder;
    private final RelationalOperation flat;

    private ExplodedJoin(String name, List<RelationalOperation.FunctionCall> lists, List<String> items,
            List<String> places, RelationalOperation.ColumnRef document, StoreRelation holder,
            RelationalOperation flat) {
        this.name = name;
        this.lists = lists;
        this.items = items;
        this.places = places;
        this.document = document;
        this.holder = holder;
        this.flat = flat;
    }

    /** A hop by a join that explodes a list: the join; what the table it lands on is; and, of the last hop of a line
     *  that holds instances, the set those are of. */
    record Hop(ExplodedJoin join, StoreRelation other, @Nullable Found<String> set) {
    }

    /** Each hop of {@code chain}, which starts at the table {@code from}, whose join explodes a list, found: nothing
     *  where the condition the hop reads explodes none. Null where no join does. {@code property}: the one the chain
     *  is a line of, for a gap's words. */
    static @Nullable List<@Nullable Found<Hop>> hops(ResolvedSet.Chain chain, String from, @Nullable String property,
            @Nullable ResolvedMapping md, LiftedViews views) {
        int joins = chain.joins().size();
        boolean any = false;
        for (int at = 0; at < joins; at++) {
            any |= explodes(chain.joins().get(at).on());
        }
        if (!any) {
            return null;
        }
        List<@Nullable Found<Hop>> out = new ArrayList<>(joins);
        Found<Landing.Place> before = null;
        for (int at = 0; at < joins; at++) {
            int hop = at;
            String reached = before == null ? from : before.value() == null ? null : before.value().table();
            Found<Landing.Place> place = before != null && before.failure() != null ? before : Found.of(() -> {
                Landing landing = chain.landing(hop);
                return landing == null ? Landing.byItsJoin(chain, hop, reached, property, md)
                        : landing.place().found();
            });
            out.add(!explodes(chain.joins().get(at).on()) ? null : Found.of(() -> {
                Landing.Place landed = place.found();
                String db = chain.db(hop);
                ExplodedJoin join = of(chain.written().get(hop).joinName(), landed.on(), db, views);
                return join == null ? null : new Hop(join, views.relation(db, landed.table()), null);
            }));
            before = place;
        }
        return out;
    }

    /** Whether {@code on} explodes a list. */
    static boolean explodes(RelationalOperation on) {
        for (RelationalOperation op : on.descendants()) {
            if (op instanceof RelationalOperation.FunctionCall call && FUNCTION.equals(call.name())) {
                return true;
            }
        }
        return false;
    }

    /** The join {@code name} of {@code db}, whose condition a hop reads as {@code on}; null where it explodes no
     *  list. */
    private static @Nullable ExplodedJoin of(String name, RelationalOperation on, String db, LiftedViews views) {
        Set<RelationalOperation.FunctionCall> found = new LinkedHashSet<>();
        lists(on, found);
        if (found.isEmpty()) {
            return null;
        }
        List<RelationalOperation.FunctionCall> lists = List.copyOf(found);
        for (int at = 0; at < lists.size(); at++) {
            RelationalOperation.FunctionCall list = lists.get(at);
            if (!(list.args().size() == 3 && list.args().get(1) instanceof RelationalOperation.Literal path
                    && path.value() instanceof String && list.args().get(2) instanceof RelationalOperation.Literal type
                    && type.value() instanceof String)) {
                throw RelOpTranslator.gap("the join '" + name + "' writes " + FUNCTION + " with other arguments than"
                        + " a value, a path and a type's name; that shape is not supported by this platform yet");
            }
            RelationalOperation of = list.args().get(0);
            if (at == 0 ? !(of instanceof RelationalOperation.ColumnRef) : !of.equals(lists.get(at - 1))) {
                // legend-engine's rule, in its words: one list, of a table's column, and the lists its items hold
                throw RelOpTranslator.gap("the join '" + name + "' explodes more than the list of one column and the"
                        + " lists its items hold, one inside another (legend-engine: \"only one unique explode allowed"
                        + " in operation in join\"); that shape is not supported by this platform yet");
            }
        }
        RelationalOperation.ColumnRef document = (RelationalOperation.ColumnRef) lists.get(0).args().get(0);
        StoreRelation holder = views.relation(document.databaseName() == null || document.databaseName().isEmpty()
                ? db : document.databaseName(), document.table());
        Set<String> taken = new LinkedHashSet<>();
        holder.columns().forEach(column -> taken.add(column.toLowerCase(java.util.Locale.ROOT)));
        List<String> items = new ArrayList<>();
        List<String> places = new ArrayList<>();
        for (int at = 0; at < lists.size(); at++) {
            items.add(untaken("exploded" + at, taken));
            places.add(untaken("exploded" + at + "_at", taken));
        }
        RelationalOperation flat = on;
        for (int at = lists.size() - 1; at >= 0; at--) {
            flat = replaced(flat, lists.get(at), column(document, items.get(at)));
        }
        return new ExplodedJoin(name, lists, items, places, document, holder, flat);
    }

    /** The table whose document holds the list, by its plain name. */
    String holder() {
        return MappingNormalizer.canonicalTable(document.table());
    }

    /** The condition of the hop from the table {@code from} to the table {@code to}, which is {@code other}: between
     *  a row of {@code from} and one of the rows the hop lands on ({@link #rows}). */
    RelationalOperation on(@Nullable String from, String to, StoreRelation other) {
        String holds = holder();
        if (holds.equals(to) == holds.equals(from)) {
            throw RelOpTranslator.gap("the join '" + name + "' explodes a list of '" + holds + "', and is taken"
                    + (holds.equals(to) ? " from that table to itself" : " between two other tables")
                    + "; that shape is not supported by this platform yet");
        }
        if (holds.equals(to)) {
            return flat;
        }
        String prefix = prefix(other);
        RelationalOperation on = null;
        for (String column : key(holder)) {
            RelationalOperation same = new RelationalOperation.Comparison(column(document, column), ComparisonOp.EQ,
                    new RelationalOperation.TargetColumnRef(prefix + column));
            on = on == null ? same : new RelationalOperation.BooleanOp(on, LogicalOp.AND, same);
        }
        if (on == null) {
            // legend-engine's rule too: it joins the rows the list's items find back to their row by its key
            throw RelOpTranslator.gap("the join '" + name + "' explodes a list of '" + holds + "', which declares no"
                    + " primary key: a hop from it joins what its items find back to their row by that key");
        }
        return on;
    }

    /** {@code name}, with what it takes to be none of {@code taken}; it joins them. */
    private static String untaken(String name, Set<String> taken) {
        String free = name;
        while (!taken.add(free.toLowerCase(java.util.Locale.ROOT))) {
            free += "_";
        }
        return free;
    }

    /**
     * The rows the hop to the table {@code to} lands on. To the holder: its rows exploded. From it: the rows of
     * {@code landed}, {@code to}'s, each once for each exploded row that joins it, that row's key and its item's
     * place beside it.
     *
     * @param other what {@code to} is
     * @param view what the pipeline the hop is of shows a condition
     */
    TypedSpec rows(String to, StoreRelation other, TypedSpec landed, BodyBuilder b, LiftedViews views,
            RelOpTranslator.PipelineView view) {
        String holds = holder();
        if (holds.equals(to)) {
            return exploded(b, views, view);
        }
        String prefix = prefix(other);
        List<String> kept = new ArrayList<>(b.columns(landed));
        key(holder).forEach(column -> kept.add(prefix + column));
        places.forEach(place -> kept.add(prefix + place));
        return b.select(b.paired(landed, exploded(b, views, view), prefix, (found, item) -> {
            Map<String, TypedSpec> reach = new LinkedHashMap<>();
            reach.put(holds, item);
            reach.put(to, found);
            return new RelOpTranslator(b, reach, null, null, view).translate(flat);
        }), kept);
    }

    /** What the holder's columns are under beside {@code other}'s: a name that starts no column of {@code other}. */
    private static String prefix(StoreRelation other) {
        String prefix = "of_";
        List<String> columns = other.columns();
        for (int at = 0; at < columns.size(); at++) {
            if (columns.get(at).startsWith(prefix)) {
                prefix = "of" + prefix;
                at = -1;
            }
        }
        return prefix;
    }

    /** That a row of the table {@code table}, whose rows are {@code relation}, is the row a hop of this join found
     *  there: the two have one key. */
    RelationalOperation same(String table, StoreRelation relation) {
        RelationalOperation on = null;
        for (String column : key(relation)) {
            RelationalOperation same = new RelationalOperation.Comparison(
                    new RelationalOperation.ColumnRef(relation.db(), table, column), ComparisonOp.EQ,
                    new RelationalOperation.TargetColumnRef(column));
            on = on == null ? same : new RelationalOperation.BooleanOp(on, LogicalOp.AND, same);
        }
        if (on == null) {
            throw RelOpTranslator.gap("the join '" + name + "' explodes a list, and '" + table + "' declares no"
                    + " primary key: a property that holds its instances goes by the rows the list's items find, to"
                    + " the instance each is, by that key");
        }
        return on;
    }

    /**
     * The id of the set that a hop of this join to instances of {@code target} is written to, found as a line through
     * any join finds its set: the one the line names ({@code setId}), else the one of the class's default id, where
     * that is a set of the class or of one below it; else the class's root. The hop is written to that id, which
     * names a set of the class, so the set checked here is the set it reads. Refused unless the set makes an instance
     * of each row of {@code landed}, which the join lands on, as it is: the hop goes from those rows to the instance
     * each is, so a set that leaves some out, or makes its instances of other rows, would leave a row of the join
     * with no instance. Legend-engine fails on such a set too.
     */
    String itsSet(String target, @Nullable String setId, StoreRelation landed, ResolvedMapping md, LiftedViews views) {
        ClassMapping named = md.set(setId != null ? setId : com.legend.model.SetId.defaultFor(target));
        if (named == null && setId != null) {
            throw RelOpTranslator.gap("the join '" + name + "' explodes a list, and is taken to the set '" + setId
                    + "', which the mapping '" + md.qualifiedName() + "' and those it includes do not have; that"
                    + " shape is not supported by this platform yet");
        }
        ClassMapping of = named != null && views.isA(named.className(), target) ? named : md.root(target);
        if (of == null) {
            throw RelOpTranslator.gap("the join '" + name + "' explodes a list, and is taken to instances of '"
                    + target + "', of which the mapping '" + md.qualifiedName() + "' and those it includes have no"
                    + " set; that shape is not supported by this platform yet");
        }
        LegacyMappingDefinition.TableReference main = of instanceof ClassMapping.Relational set
                && set.filter() == null && !set.distinct() && set.groupBy().isEmpty() && set.extendsSetId() == null
                && set.aggregation() == null ? md.mainNameOf(set) : null;
        if (main == null || !landed.is(views.relation(main.database(), main.table()))) {
            throw RelOpTranslator.gap("the join '" + name + "' explodes a list, and is taken to instances of '"
                    + target + "' that its set '" + ResolvedMapping.idOf(of) + "' does not make of the rows of '"
                    + landed.table() + "' as they are (it is not a relational set, or it filters, groups, is"
                    + " distinct, extends another set, or reads another table or view); that shape is not supported"
                    + " by this platform yet");
        }
        return ResolvedMapping.idOf(of);
    }

    /** The holder's rows, each once for each item of the list, and of each list an item holds: the item of each
     *  beside the row. */
    private TypedSpec exploded(BodyBuilder b, LiftedViews views, RelOpTranslator.PipelineView view) {
        TypedSpec rows = holder.rows(b, views);
        for (int at = 0; at < lists.size(); at++) {
            RelationalOperation.FunctionCall list = lists.get(at);
            RelationalOperation of = at == 0 ? document : column(document, items.get(at - 1));
            String path = (String) ((RelationalOperation.Literal) list.args().get(1)).value();
            String type = (String) ((RelationalOperation.Literal) list.args().get(2)).value();
            rows = b.exploded(rows, "row", items.get(at), places.get(at), row -> b.toMany(SemiStructuredPath.read(b,
                    new RelOpTranslator(b, Map.of(holder(), row), null, null, view).translate(of), path),
                    SemiStructuredArrays.pureType(type)));
        }
        return rows;
    }

    /** The columns of {@code relation}'s primary key, in the order declared. */
    private static List<String> key(StoreRelation relation) {
        if (relation.view() == null) {
            return relation.primaryKey();
        }
        List<String> key = new ArrayList<>();
        for (DatabaseDefinition.ViewDefinition.ViewColumnMapping column : relation.view().columnMappings()) {
            if (column.primaryKey()) {
                key.add(column.name());
            }
        }
        return key;
    }

    private static RelationalOperation.ColumnRef column(RelationalOperation.ColumnRef beside, String column) {
        return new RelationalOperation.ColumnRef(beside.databaseName(), beside.table(), column);
    }

    /** The lists {@code op} explodes, each once, one that another is of before it. */
    private static void lists(RelationalOperation op, Set<RelationalOperation.FunctionCall> out) {
        for (RelationalOperation child : op.children()) {
            lists(child, out);
        }
        if (op instanceof RelationalOperation.FunctionCall call && FUNCTION.equals(call.name())) {
            out.add(call);
        }
    }

    private static RelationalOperation replaced(RelationalOperation op, RelationalOperation what,
            RelationalOperation with) {
        return op.equals(what) ? with : op.mapChildren(child -> replaced(child, what, with));
    }
}
