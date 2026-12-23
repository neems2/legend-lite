package com.legend.compiler.element;

import com.legend.model.MappingDefinition;
import com.legend.model.MappingExpansion;
import com.legend.model.MappingInclude;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** SPIKE: which mapping of a mapping's includes writes each class, read from the records, so only a mapping that maps
 *  the class asked for is expanded. */
public final class MappingSets {

    private final ModelContext ctx;
    private final Map<String, Includes> includes = new HashMap<>();
    private final Map<List<String>, Optional<MappingDefinition.ClassBinding>> found = new HashMap<>();
    private final Map<List<String>, List<MappingDefinition.ClassBinding>> sets = new HashMap<>();

    private record Includes(Set<String> order, List<String> direct, Map<String, List<String>> byClass, Map<String, String> byId,
            Map<String, List<String>> byAssociation) {
    }

    private MappingSets(ModelContext ctx) {
        this.ctx = ctx;
    }

    public static MappingSets of(ModelContext ctx) {
        return ctx.derived(MappingSets.class, MappingSets::new);
    }

    private @com.legend.base.Nullable MappingExpansion record(String mapping) {
        return ctx.index().flatMap(ix -> ix.record(mapping)).orElse(null);
    }

    private boolean exists(String mapping) {
        return record(mapping) != null || ctx.findMapping(mapping).isPresent();
    }

    private List<String> direct(String mapping) {
        MappingExpansion r = record(mapping);
        List<MappingInclude> written = r != null ? r.includes()
                : ctx.findMapping(mapping).map(MappingDefinition::includes).orElse(List.of());
        List<String> out = new ArrayList<>();
        for (MappingInclude inc : written) {
            String path = inc.mappingPath();
            if (!path.contains("::") && mapping.contains("::")) {
                String inPkg = mapping.substring(0, mapping.lastIndexOf("::")) + "::" + path;
                path = exists(inPkg) ? inPkg : path;
            }
            out.add(path);
        }
        return out;
    }

    private Includes includes(String mapping) {
        Includes known = includes.get(mapping);
        if (known == null) {
            LinkedHashSet<String> order = new LinkedHashSet<>();
            walk(mapping, order);
            Map<String, List<String>> byClass = new HashMap<>();
            Map<String, String> byId = new HashMap<>();
            Map<String, List<String>> byAssociation = new HashMap<>();
            for (String m : order) {
                MappingExpansion r = record(m);
                List<MappingExpansion.BoundSet> written = r != null ? r.boundSets() : ctx.findMapping(m).map(d ->
                        d.classBindings().stream().map(cb -> new MappingExpansion.BoundSet(cb.classFqn(),
                                com.legend.model.SetId.of(cb))).toList()).orElse(List.of());
                for (MappingExpansion.BoundSet b : written) {
                    List<String> writers = byClass.computeIfAbsent(b.classFqn(), k -> new ArrayList<>());
                    if (writers.isEmpty() || !writers.get(writers.size() - 1).equals(m)) {
                        writers.add(m);
                    }
                    byId.putIfAbsent(b.setId(), m);
                }
                for (String a : r != null ? r.boundAssociations() : ctx.findMapping(m).map(d -> d.associationBindings().stream()
                        .map(MappingDefinition.AssociationBinding::associationFqn).toList()).orElse(List.of())) {
                    byAssociation.computeIfAbsent(a, k -> new ArrayList<>()).add(m);
                }
            }
            known = new Includes(order, direct(mapping), byClass, byId, byAssociation);
            includes.put(mapping, known);
        }
        return known;
    }

    private void walk(String mapping, Set<String> order) {
        if (order.add(mapping)) {
            for (String inc : direct(mapping)) {
                walk(inc, order);
            }
        }
    }

    /** {@code classFqn}'s sets over the mapping and its includes, own first, in include order. */
    public List<MappingDefinition.ClassBinding> ofClass(String mapping, String classFqn) {
        List<String> key = List.of(mapping, classFqn);
        List<MappingDefinition.ClassBinding> known = sets.get(key);
        if (known == null) {
            known = new ArrayList<>();
            for (String m : includes(mapping).byClass().getOrDefault(classFqn, List.of())) {
                known.addAll(ctx.findMapping(m).orElseThrow().bindings().ofClass(classFqn));
            }
            sets.put(key, known);
        }
        return known;
    }

    /** The same over several classes, each mapping's in its declaration order. */
    public List<MappingDefinition.ClassBinding> ofClasses(String mapping, java.util.Collection<String> classes) {
        Set<String> writers = new HashSet<>();
        Includes in = includes(mapping);
        for (String c : classes) {
            writers.addAll(in.byClass().getOrDefault(c, List.of()));
        }
        List<MappingDefinition.ClassBinding> out = new ArrayList<>();
        for (String m : in.order()) {
            if (writers.contains(m)) {
                out.addAll(ctx.findMapping(m).orElseThrow().bindings().ofClasses(classes));
            }
        }
        return out;
    }

    /** Whether a mapping of the includes of {@code mapping}, or itself, may write a set of the class. */
    public boolean mayWrite(String mapping, String classFqn) {
        return includes(mapping).byClass().containsKey(classFqn);
    }

    /** The mappings that may write a set of the class, own first, in include order. */
    public List<String> writers(String mapping, String classFqn) {
        return includes(mapping).byClass().getOrDefault(classFqn, List.of());
    }

    /** The association's binding over the mapping and its includes, own first. */
    public Optional<MappingDefinition.AssociationBinding> association(String mapping, String associationFqn) {
        for (String m : includes(mapping).byAssociation().getOrDefault(associationFqn, List.of())) {
            MappingDefinition.AssociationBinding hit = ctx.findMapping(m).orElseThrow().associationBinding(associationFqn);
            if (hit != null) {
                return Optional.of(hit);
            }
        }
        return Optional.empty();
    }

    /** The set of the id over the mapping and its includes, own first; null where none is written or it is refused. */
    public MappingDefinition.@com.legend.base.Nullable ClassBinding withId(String mapping, String setId) {
        String writer = includes(mapping).byId().get(setId);
        return writer == null ? null : ctx.findMapping(writer).orElseThrow().bindings().withSetId(setId);
    }

    /** The set a function realizes: its name starts with its mapping's path, or it is the user's own code, which a
     *  clean-sheet mapping of the includes names. */
    public MappingDefinition.@com.legend.base.Nullable ClassBinding realizedBy(String mapping, String functionFqn) {
        int sigil = functionFqn.indexOf('$');
        Set<String> order = includes(mapping).order();
        if (sigil > 0 && record(functionFqn.substring(0, sigil)) != null) {
            String owner = functionFqn.substring(0, sigil);
            return order.contains(owner) ? ctx.findMapping(owner).orElseThrow().bindings().realizedBy(functionFqn) : null;
        }
        for (String m : order) {
            if (record(m) == null) {
                MappingDefinition.ClassBinding b = ctx.findMapping(m).map(d -> d.bindings().realizedBy(functionFqn)).orElse(null);
                if (b != null) {
                    return b;
                }
            }
        }
        return null;
    }

    /** What {@code find} answers for the mapping, class and set id, worked out once. */
    public MappingDefinition.@com.legend.base.Nullable ClassBinding once(String mapping, String classFqn,
            @com.legend.base.Nullable String setId,
            java.util.function.Supplier<MappingDefinition.@com.legend.base.Nullable ClassBinding> find) {
        List<String> key = List.of(mapping, classFqn, setId == null ? "" : setId);
        Optional<MappingDefinition.ClassBinding> known = found.get(key);
        if (known == null) {
            known = Optional.ofNullable(find.get());
            found.put(key, known);
        }
        return known.orElse(null);
    }
}
