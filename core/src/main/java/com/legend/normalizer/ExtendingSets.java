// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.base.Nullable;
import com.legend.compiler.ModelBuilder;
import com.legend.error.CompileKind;
import com.legend.error.LegendCompileException;
import com.legend.error.ModelException;
import com.legend.model.ClassDefinition;
import com.legend.model.ClassMapping;
import com.legend.model.LegacyMappingDefinition;
import com.legend.model.PropertyMapping;
import com.legend.protocol.TypeExpression;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A SET THAT EXTENDS ANOTHER ({@code *Person[q] extends [p]: Relational {...}}), read as both upstreams read it.
 *
 * <p>It inherits its parent's lines of every property it has no line for, by the property's name whatever set a line
 * goes to (legend-pure's {@code allPropertyMappings}); its parent's table where it names none and its own lines read
 * none (legend-engine's {@code RelationalCompilerExtension}); its parent's {@code ~filter}, {@code ~groupBy} and
 * {@code ~primaryKey} where it writes none, and {@code ~distinct} where either does (legend-pure's
 * {@code resolveFilter} and its siblings).
 *
 * <p>ITS COMPILE CHECKS ARE OF WHAT IT WRITES ({@link #written}): a line it inherits was checked where it was written,
 * from the table it was written over. What lite cannot read of its parent is refused where a query reads it: the whole
 * set where its parent is itself or no relational set ({@link Inherited#refused}), a property where its line goes
 * through a join from the parent's table and the set has another ({@link Inherited#unread}).
 *
 * <p>The rules legend-pure alone holds of an {@code extends} are {@link #refusal}'s, asked with its other structure
 * rules ({@link MappingValidation#structure}).
 */
final class ExtendingSets {

    private ExtendingSets() {
    }

    /**
     * What an extending relational set holds beside its own: {@code lines}, how many of its lines, the first ones, it
     * inherits; {@code table} and {@code filter}, whether its main table and its {@code ~filter} are none it writes;
     * {@code unread}, by name, the inherited properties lite gives no value, each with why; {@code refused}, why lite
     * cannot read the set at all, or null.
     */
    record Inherited(int lines, boolean table, boolean filter, Map<String, String> unread,
            @Nullable ModelException refused) {
    }

    /** {@code r} with each of its relational sets that extend another holding what it inherits. */
    static ResolvedMapping resolve(ResolvedMapping r, ModelBuilder model) {
        List<ClassMapping> sets = r.classMappings();
        if (sets.stream().allMatch(cm -> cm.extendsSetId() == null)) {
            return r;
        }
        Map<String, ClassMapping> visible = r.visibleSets();
        List<ClassMapping> resolved = new ArrayList<>(sets.size());
        Map<String, Inherited> inherited = new LinkedHashMap<>();
        for (ClassMapping cm : sets) {
            if (cm instanceof ClassMapping.Relational child && child.extendsSetId() != null) {
                ModelException refused = unreadable(child, visible);
                Map<String, String> unread = new LinkedHashMap<>();
                ClassMapping.Relational whole = refused != null ? child
                        : withInherited(child, visible, unread, r.qualifiedName(), model);
                inherited.put(ResolvedMapping.idOf(child), new Inherited(
                        whole.propertyMappings().size() - child.propertyMappings().size(),
                        child.mainTable() == null, child.filter() == null, unread, refused));
                resolved.add(whole);
            } else {
                resolved.add(cm);
            }
        }
        return r.withInherited(r.raw().withClassMappings(resolved), inherited);
    }

    /** {@code set}, one an including mapping sees among {@code visible}, holding what it inherits where lite can read
     *  its parent. */
    static ClassMapping withInherited(ClassMapping set, Map<String, ClassMapping> visible, String mapping,
            ModelBuilder model) {
        return set instanceof ClassMapping.Relational child && child.extendsSetId() != null
                && unreadable(child, visible) == null
                ? withInherited(child, visible, new LinkedHashMap<>(), mapping, model) : set;
    }

    /** Both upstreams' rule: the set {@code cm} extends is one of its mapping's or its includes'. */
    static void requireParent(ClassMapping cm, ResolvedMapping r) {
        String parent = cm.extendsSetId();
        if (parent != null && (cm instanceof ClassMapping.Relational || cm instanceof ClassMapping.Pure)
                && r.set(parent) == null && !r.writes(parent)) {
            throw new ModelException(LegendCompileException.Phase.NORMALIZE, CompileKind.MISSING_MEMBER,
                    List.of("extends class mapping", parent, "mapping", r.qualifiedName()));
        }
    }

    /** Why {@code child} cannot be read through its parents: one of them is itself, or none lite holds as a relational
     *  set. */
    static @Nullable ModelException unreadable(ClassMapping.Relational child, Map<String, ClassMapping> visible) {
        Set<String> chain = new HashSet<>();
        ClassMapping.Relational at = child;
        while (at.extendsSetId() != null) {
            if (!chain.add(ResolvedMapping.idOf(at))) {
                return MappingReferences.refused(CompileKind.EXTENDS_ITSELF, ResolvedMapping.idOf(at));
            }
            if (!(visible.get(at.extendsSetId()) instanceof ClassMapping.Relational parent)) {
                return MappingReferences.refused(CompileKind.EXTENDS_NOT_RELATIONAL, ResolvedMapping.idOf(at));
            }
            at = parent;
        }
        return null;
    }

    /** {@code child} after what it inherits, its own lines last; {@link #unreadable} answered null for it. */
    private static ClassMapping.Relational withInherited(ClassMapping.Relational child,
            Map<String, ClassMapping> visible, Map<String, String> unread, String mapping, ModelBuilder model) {
        ClassMapping.Relational above = (ClassMapping.Relational) java.util.Objects.requireNonNull(
                visible.get(child.extendsSetId()));
        ClassMapping.Relational parent = above.extendsSetId() == null ? above
                : withInherited(above, visible, new LinkedHashMap<>(), mapping, model);
        LegacyMappingDefinition.TableReference from = parent.mainTable() != null ? parent.mainTable()
                : MappingNormalizer.inferMainTableQuiet(parent);
        LegacyMappingDefinition.TableReference table = table(child, from);
        boolean sameTable = table == null || table.equals(from);
        Set<String> own = new HashSet<>();
        for (PropertyMapping line : child.propertyMappings()) {
            own.add(line.propertyName());
        }
        List<PropertyMapping> lines = new ArrayList<>();
        Map<String, String> targetSets = new LinkedHashMap<>();
        for (PropertyMapping line : parent.propertyMappings()) {
            String property = line.propertyName();
            if (own.contains(property) || !sameProperty(line, child.className(), parent.className(), model)) {
                continue;
            }
            if (!sameTable && throughAJoin(line)) {
                unread.put(property, "Mapping error: the set '" + ResolvedMapping.idOf(child) + "' of the table '"
                        + java.util.Objects.requireNonNull(table).table() + "' inherits '" + property
                        + "', whose join starts at the table '"
                        + (from == null ? "" : from.table()) + "'; mapping=" + mapping);
                continue;
            }
            lines.add(line);
            String target = parent.propertyTargetSets().get(property);
            if (target != null) {
                targetSets.put(property, target);
            }
        }
        lines.addAll(child.propertyMappings());
        targetSets.putAll(child.propertyTargetSets());
        return new ClassMapping.Relational(child.className(), child.setId(), child.extendsSetId(), child.root(), table,
                child.filter() != null ? child.filter() : parent.filter(),
                child.distinct() || parent.distinct(),
                child.groupBy().isEmpty() ? parent.groupBy() : child.groupBy(),
                child.primaryKey().isEmpty() ? parent.primaryKey() : child.primaryKey(),
                lines, child.sourceUrl(), targetSets, child.aggregation());
    }

    /** The table {@code child} is read from: the one it names, else the one its own lines read, else its parent's
     *  ({@code from}). Null where its own lines read several: the set's own error, which its checks raise. */
    private static LegacyMappingDefinition.@Nullable TableReference table(ClassMapping.Relational child,
            LegacyMappingDefinition.@Nullable TableReference from) {
        if (child.mainTable() != null) {
            return child.mainTable();
        }
        LegacyMappingDefinition.TableReference own;
        try {
            own = MappingNormalizer.inferMainTable(child);
        } catch (ModelException several) {
            return null;
        }
        return own != null ? own : from;
    }

    /** Whether {@code line}, one of {@code parent}'s, maps a property {@code child} has as {@code parent} has it: any
     *  of a class's supertype's does, and a local one. */
    private static boolean sameProperty(PropertyMapping line, String child, String parent, ModelBuilder model) {
        if (line instanceof PropertyMapping.LocalProperty || model.knowledge().isSubtype(child, parent)) {
            return true;
        }
        TypeExpression type = type(child, line.propertyName(), model);
        return type != null && type.equals(type(parent, line.propertyName(), model));
    }

    private static @Nullable TypeExpression type(String owner, String property, ModelBuilder model) {
        ClassDefinition cd = MissProbe.knownMiss(model.knowledge().hierarchyClass(owner));
        return cd == null ? null : model.knowledge().propertyType(cd, property);
    }

    /** Whether {@code line} reads its value through a join, its own or one of a line inside it. */
    private static boolean throughAJoin(PropertyMapping line) {
        return switch (line) {
            case PropertyMapping.Join ignored -> true;
            case PropertyMapping.JoinTerminalColumn ignored -> true;
            case PropertyMapping.OtherwiseEmbedded ignored -> true;
            case PropertyMapping.Expression e -> navigates(e.expression());
            case PropertyMapping.EnumeratedExpression e -> navigates(e.expression());
            case PropertyMapping.LocalProperty l -> throughAJoin(l.body());
            case PropertyMapping.Embedded e -> e.propertyMappings().stream().anyMatch(ExtendingSets::throughAJoin);
            case PropertyMapping.Column ignored -> false;
            case PropertyMapping.EnumeratedColumn ignored -> false;
            case PropertyMapping.InlineEmbedded ignored -> false;
        };
    }

    private static boolean navigates(com.legend.model.RelationalOperation op) {
        return op.descendants().stream().anyMatch(o -> o instanceof com.legend.model.RelationalOperation.JoinNavigation);
    }

    /** {@code set} as it is written, its inherited lines and filter left out ({@code from}, what it inherits): what its
     *  compile checks are of. */
    static ClassMapping.Relational written(ClassMapping.Relational set, Inherited from) {
        return new ClassMapping.Relational(set.className(), set.setId(),
                set.extendsSetId(), set.root(), set.mainTable(), from.filter() ? null : set.filter(), set.distinct(),
                set.groupBy(), set.primaryKey(),
                set.propertyMappings().subList(from.lines(), set.propertyMappings().size()), set.sourceUrl(),
                set.propertyTargetSets(), set.aggregation());
    }

    /**
     * By name, the properties a model-to-model set would inherit, each with why it has no value: legend-pure refuses
     * the mapping, and legend-engine reads each as empty.
     */
    static Map<String, String> notInherited(ClassMapping.Pure set, ResolvedMapping r, ModelBuilder model) {
        if (set.extendsSetId() == null) {
            return Map.of();
        }
        Set<String> own = new HashSet<>();
        for (ClassMapping.Pure.PropertyBinding line : set.propertyBindings()) {
            own.add(line.propertyName());
        }
        String why = String.valueOf(MappingReferences.refused(CompileKind.EXTENDS_NOT_APPLICABLE, MODEL_TO_MODEL)
                .getMessage());
        Map<String, String> none = new LinkedHashMap<>();
        Set<String> chain = new HashSet<>();
        for (ClassMapping at = r.set(set.extendsSetId()); at != null && chain.add(ResolvedMapping.idOf(at));
                at = r.set(at.extendsSetId())) {
            for (String property : propertiesMapped(at)) {
                if (!own.contains(property) && type(set.className(), property, model) != null) {
                    none.put(property, why);
                }
            }
        }
        return none;
    }

    private static List<String> propertiesMapped(ClassMapping set) {
        return switch (set) {
            case ClassMapping.Relational r -> r.propertyMappings().stream().map(PropertyMapping::propertyName).toList();
            case ClassMapping.Pure p -> p.propertyBindings().stream()
                    .map(ClassMapping.Pure.PropertyBinding::propertyName).toList();
            case ClassMapping.RelationFunction f -> f.columns().stream()
                    .map(ClassMapping.RelationFunction.Col::property).toList();
            case ClassMapping.Union ignored -> List.of();
            case ClassMapping.Inheritance ignored -> List.of();
        };
    }

    private static final String MODEL_TO_MODEL = "Model to Model Pure";

    /**
     * LEGEND-PURE'S RULES of a set that extends another, the first it breaks: the set is a relational one or a
     * relation function's, none of its parents is itself or of another kind, it maps its parent's class or the one
     * class that extends; and a relational one names no main table and reads one table with its parent.
     */
    static @Nullable ModelException refusal(ClassMapping cm, ResolvedMapping r, ModelBuilder model) {
        String parentId = cm.extendsSetId();
        if (parentId == null) {
            return null;
        }
        String id = ResolvedMapping.idOf(cm);
        ClassMapping parent = r.set(parentId);
        switch (cm) {
            case ClassMapping.Pure ignored -> {
                return MappingReferences.refused(CompileKind.EXTENDS_NOT_APPLICABLE, MODEL_TO_MODEL);
            }
            case ClassMapping.Union ignored -> {
                return MappingReferences.refused(CompileKind.EXTENDS_NOT_APPLICABLE, "Operation");
            }
            case ClassMapping.Inheritance ignored -> {
                return MappingReferences.refused(CompileKind.EXTENDS_NOT_APPLICABLE, "Operation");
            }
            case ClassMapping.Relational child -> {
                ModelException refused = tableRefusal(child, parent, r, model);
                if (refused != null) {
                    return refused;
                }
            }
            case ClassMapping.RelationFunction ignored -> {
                if (parentId.equals(id)) {
                    return MappingReferences.refused(CompileKind.EXTENDS_ITSELF, id);
                }
                if (parent == null && !r.writes(parentId)) {
                    return MappingReferences.refused(CompileKind.EXTENDS_UNKNOWN, parentId);
                }
            }
        }
        if (parent == null) {
            return null;    // a set the model does not keep: its class is not known here
        }
        if (!parent.className().equals(cm.className())) {
            ClassDefinition mapped = MissProbe.knownMiss(model.knowledge().hierarchyClass(cm.className()));
            List<String> supers = mapped == null ? List.of()
                    : com.legend.compiler.KnowledgeLayer.superClassFqns(mapped);
            if (!supers.contains(parent.className())) {
                return MappingReferences.refused(CompileKind.EXTENDS_OF_ANOTHER_CLASS,
                        MappingReferences.simpleName(cm.className()),
                        MappingReferences.simpleName(parent.className()), id, parentId);
            }
            if (supers.size() > 1) {
                return MappingReferences.refused(CompileKind.EXTENDS_OF_SEVERAL_SUPERTYPES,
                        MappingReferences.simpleName(cm.className()));
            }
        }
        return cm instanceof ClassMapping.RelationFunction && !(parent instanceof ClassMapping.RelationFunction)
                ? MappingReferences.refused(CompileKind.EXTENDS_OF_ANOTHER_KIND, metaclass(cm), metaclass(parent))
                : null;
    }

    /** legend-pure's rules of an extending relational set's parent and table ({@code
     *  RelationalInstanceSetImplementationProcessor}). */
    private static @Nullable ModelException tableRefusal(ClassMapping.Relational child, @Nullable ClassMapping parent,
            ResolvedMapping r, ModelBuilder model) {
        Inherited from = java.util.Objects.requireNonNull(r.inherited(child), "what an extending set inherits");
        if (from.refused() != null) {
            return from.refused();
        }
        if (!from.table()) {
            return MappingReferences.refused(CompileKind.EXTENDS_WITH_MAIN_TABLE, ResolvedMapping.idOf(child));
        }
        ClassMapping.Relational above = (ClassMapping.Relational) java.util.Objects.requireNonNull(parent);
        List<LegacyMappingDefinition.TableReference> tables =
                new ArrayList<>(MappingNormalizer.tablesRead(written(child, from)));
        LegacyMappingDefinition.TableReference its = above.mainTable() != null ? above.mainTable()
                : MappingNormalizer.inferMainTableQuiet(above);
        if (its != null) {
            tables.add(its);
        }
        try {
            MappingNormalizer.requireOneTable(child, tables, model);
            return null;
        } catch (ModelException several) {
            return several;
        }
    }

    /** A set's class in legend-pure's metamodel. */
    private static String metaclass(ClassMapping set) {
        return switch (set) {
            case ClassMapping.Relational ignored -> "RootRelationalInstanceSetImplementation";
            case ClassMapping.Pure ignored -> "PureInstanceSetImplementation";
            case ClassMapping.RelationFunction ignored -> "RelationFunctionInstanceSetImplementation";
            case ClassMapping.Union ignored -> "OperationSetImplementation";
            case ClassMapping.Inheritance ignored -> "OperationSetImplementation";
        };
    }
}
