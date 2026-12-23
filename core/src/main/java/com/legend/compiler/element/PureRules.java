// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.element;

import com.legend.compiler.ModelBuilder;
import com.legend.compiler.NameUniverse;
import com.legend.compiler.element.type.PlatformTypes;
import com.legend.error.CompileKind;
import com.legend.error.LegendCompileException;
import com.legend.error.ModelException;
import com.legend.model.ClassDefinition;
import com.legend.protocol.TypeExpression;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * LEGEND-PURE'S OWN RULES OF A MODEL: the ones legend-pure 5.99.0 holds of a model legend-engine 4.145.0 compiles, the
 * mirror of {@link EngineRules}. Held by the compile check of legend-pure's edition and of lite's
 * ({@code EditionRules.MappingChecks.upstreamRules}), never by the model's build. The rules of a function's body are
 * the type-checker's ({@code compiler.spec.MilestoningChecks}).
 *
 * <p>Read off legend-pure's own compile tests (the legend-pure compile parity ledger,
 * {@code docs/pure-compile-parity-ledger.tsv}) and its sources; legend-engine's verdict on the same models, run.
 */
public final class PureRules {

    private PureRules() {
    }

    /** Every refusal of these rules, by the path of the element refused; empty when the model holds them. The boot
     *  layer's elements are the platform's and are not asked. */
    public static Map<String, ModelException> check(ModelBuilder model, NameUniverse boot) {
        Map<String, ModelException> refused = new LinkedHashMap<>();
        if (Temporal.anyTemporal(model)) {
            model.classes().filter(cd -> !boot.contains(cd.qualifiedName())).forEach(cd -> {
                ModelException temporal = temporalHierarchy(model, cd);
                if (temporal != null) {
                    refused.put(cd.qualifiedName(), temporal);
                }
            });
        }
        return refused;
    }

    /** A class's temporal stereotypes (MilestoningClassValidator): one, its topmost superclasses' together; the same at
     *  every level of a hierarchy; and no declared property of a name they generate. */
    private static @com.legend.base.Nullable ModelException temporalHierarchy(ModelBuilder model, ClassDefinition cd) {
        Set<MilestoningStrategy> own = Temporal.written(cd);
        Set<String> topmost = topmost(model, cd);
        EnumSet<MilestoningStrategy> theirs = EnumSet.noneOf(MilestoningStrategy.class);
        topmost.forEach(fqn -> model.findClass(fqn).ifPresent(top -> theirs.addAll(Temporal.written(top))));
        if (!own.isEmpty()) {
            if (theirs.size() > 1) {
                return refusal(cd, CompileKind.TEMPORAL_STEREOTYPES_SEVERAL, cd.qualifiedName(),
                        String.join(", ", new TreeSet<>(theirs.stream().map(MilestoningStrategy::stereotype).toList())));
            }
            Set<String> generated = new TreeSet<>(Set.of("milestoning"));
            theirs.forEach(s -> generated.addAll(s.dates()));
            List<String> declared = cd.properties().stream().map(ClassDefinition.PropertyDefinition::name)
                    .filter(generated::contains).sorted().toList();
            if (!declared.isEmpty()) {
                return refusal(cd, CompileKind.TEMPORAL_PROPERTIES_RESERVED, cd.qualifiedName(),
                        String.join(", ", generated), String.join(", ", declared));
            }
        }
        if (extendsAny(cd)) {
            return null;
        }
        String supertypes = (topmost.size() == 1 ? "supertype " : "supertypes ") + String.join(", ", topmost);
        if (theirs.isEmpty()) {
            return own.isEmpty() ? null : refusal(cd, CompileKind.TEMPORAL_SUPERTYPE_NOT_TEMPORAL, cd.qualifiedName(),
                    first(own).stereotype(), supertypes + (topmost.size() == 1 ? " is" : " are"));
        }
        String have = supertypes + (topmost.size() == 1 ? " has" : " have");
        if (own.isEmpty()) {
            return refusal(cd, CompileKind.TEMPORAL_STEREOTYPE_MISSING, have, first(theirs).stereotype());
        }
        return first(own) == first(theirs) ? null : refusal(cd, CompileKind.TEMPORAL_STEREOTYPES_DIFFER,
                cd.qualifiedName(), first(own).stereotype(), have, first(theirs).stereotype());
    }

    /** The classes that extend Any directly among {@code cd} and its superclasses, in name order. */
    private static Set<String> topmost(ModelBuilder model, ClassDefinition cd) {
        Set<String> out = new TreeSet<>();
        Set<String> seen = new HashSet<>(Set.of(PlatformTypes.ANY));
        ArrayDeque<ClassDefinition> todo = new ArrayDeque<>(List.of(cd));
        while (!todo.isEmpty()) {
            ClassDefinition next = todo.removeFirst();
            if (!seen.add(next.qualifiedName())) {
                continue;
            }
            if (extendsAny(next)) {
                out.add(next.qualifiedName());
            }
            for (TypeExpression sup : next.superClasses()) {
                model.findClass(TypeClassifier.headFqn(sup)).ifPresent(todo::add);
            }
        }
        return out;
    }

    /** Whether {@code cd} extends Any directly: it writes no superclass, or writes Any. */
    private static boolean extendsAny(ClassDefinition cd) {
        return cd.superClasses().isEmpty()
                || cd.superClasses().stream().anyMatch(sup -> PlatformTypes.ANY.equals(TypeClassifier.headFqn(sup)));
    }

    private static MilestoningStrategy first(Set<MilestoningStrategy> strategies) {
        return strategies.iterator().next();
    }

    private static ModelException refusal(ClassDefinition cd, CompileKind kind, String... operands) {
        return new ModelException(LegendCompileException.Phase.MODEL, kind, List.of(operands), cd.qualifiedName());
    }
}
