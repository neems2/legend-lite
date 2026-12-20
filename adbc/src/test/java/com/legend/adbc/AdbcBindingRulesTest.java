// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.testing.Runfile;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;

/**
 * The binding's own rules, over its jar as Bazel built it ({@code DuckBindingRulesTest}'s, and two more): downcalls by
 * symbol and exact handles, one class that makes the one callback, no foreign memory in what it hands its callers --
 * and NO DATABASE NAMED IN IT, which is what lets a database be added without touching it.
 */
class AdbcBindingRulesTest {

    private static final JavaClasses BINDING = imported();

    /** The one class that looks a method up, its own, to make the function an Arrow structure is released by. */
    private static final String CALLBACKS = "com.legend.adbc.ArrowRow$Released";

    private static JavaClasses imported() {
        try (JarFile jar = new JarFile(Runfile.property("adbc.binding.jar").toFile())) {
            return new ClassFileImporter().importJar(jar);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static DescribedPredicate<JavaClass> butTheCallbacks() {
        return new DescribedPredicate<>("a class but the callbacks'") {
            @Override
            public boolean test(JavaClass c) {
                return !c.getName().equals(CALLBACKS);
            }
        };
    }

    @Test
    void theBindingIsNotEmpty() {
        assertTrue(BINDING.containPackage("com.legend.adbc") && BINDING.size() >= 12,
                "the binding's jar held " + BINDING.size() + " classes: the rules are not looking");
        assertTrue(BINDING.contain(CALLBACKS), "no class " + CALLBACKS + ": the rules except nothing that is there");
    }

    @Test
    void noReflection() {
        noClasses()
                .should().dependOnClassesThat().resideInAPackage("java.lang.reflect..")
                .orShould().accessTargetWhere(new DescribedPredicate<JavaAccess<?>>("a reflective Class method") {
                    @Override
                    public boolean test(JavaAccess<?> a) {
                        return a.getTargetOwner().isEquivalentTo(Class.class) && a.getName().matches(
                                "forName|getRecordComponents|getDeclared\\w*|getMethods?|getFields?"
                                        + "|getConstructors?|newInstance");
                    }
                })
                .as("the binding finds no class or member by name: a driver's functions are its table's")
                .check(BINDING);
    }

    @Test
    void ofJavaLangInvokeTheHandleAloneCalledExactly() {
        noClasses().that(butTheCallbacks())
                .should().dependOnClassesThat(new DescribedPredicate<JavaClass>(
                        "a java.lang.invoke class other than MethodHandle") {
                    @Override
                    public boolean test(JavaClass c) {
                        return c.getPackageName().equals("java.lang.invoke")
                                && !c.isEquivalentTo(java.lang.invoke.MethodHandle.class)
                                // a lambda's and a string concatenation's, the compiler's own
                                && !c.getSimpleName().matches("LambdaMetafactory|StringConcatFactory");
                    }
                })
                .orShould().callMethodWhere(new DescribedPredicate<>("a MethodHandle method other than invokeExact") {
                    @Override
                    public boolean test(JavaMethodCall call) {
                        return call.getTargetOwner().isEquivalentTo(java.lang.invoke.MethodHandle.class)
                                && !call.getName().equals("invokeExact");
                    }
                })
                .as("a downcall's handle, called by invokeExact: no Lookup, no bound or adapted handle, no invoke")
                .check(BINDING);
    }

    @Test
    void whatItsCallersHoldTakesAndGivesNoHandleAndNoMemory() {
        noMethods()
                .that().arePublic().and().areDeclaredInClassesThat().arePublic()
                .should(new ArchCondition<JavaMethod>("take or give a handle or foreign memory") {
                    @Override
                    public void check(JavaMethod m, ConditionEvents events) {
                        List<JavaClass> types = new ArrayList<>(m.getRawParameterTypes());
                        types.add(m.getRawReturnType());
                        if (types.stream().anyMatch(t -> t.getPackageName().startsWith("java.lang.foreign")
                                || t.getPackageName().equals("java.lang.invoke"))) {
                            events.add(SimpleConditionEvent.satisfied(m,
                                    m.getFullName() + " takes or gives a handle or foreign memory"));
                        }
                    }
                })
                .as("the binding's public methods are over Java values: a caller calls no handle and holds no memory")
                .check(BINDING);
    }

    /** A database is a driver's library, its entry point and its options, every one the caller's: no class of the
     *  binding holds a database's name, so none can do something for one of them. */
    @Test
    void itNamesNoDatabase() throws IOException {
        List<String> named = new ArrayList<>();
        int read = 0;
        try (JarFile jar = new JarFile(Runfile.property("adbc.binding.jar").toFile())) {
            for (JarEntry entry : java.util.Collections.list(jar.entries())) {
                if (!entry.getName().endsWith(".class")) {
                    continue;
                }
                read++;
                String constants = new String(jar.getInputStream(entry).readAllBytes(), StandardCharsets.ISO_8859_1)
                        .toLowerCase(Locale.ROOT);
                for (String database : List.of("duckdb", "postgres", "snowflake", "databricks", "bigquery", "mysql",
                        "mariadb", "singlestore", "sqlite", "clickhouse", "trino", "redshift", "sqlserver", "oracle")) {
                    if (constants.contains(database)) {
                        named.add(entry.getName() + " names " + database);
                    }
                }
            }
        }
        assertTrue(read >= 12, "read " + read + " classes: the rule is not looking");
        assertEquals(List.of(), named);
    }
}
