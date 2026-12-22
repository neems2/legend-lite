// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.equivalence.harvest;

import org.junit.runner.Description;
import org.junit.runner.JUnitCore;
import org.junit.runner.Request;
import org.junit.runner.Result;
import org.junit.runner.notification.Failure;
import org.junit.runner.notification.RunListener;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.finos.legend.pure.m3.serialization.runtime.PureRuntime;
import org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * THE LEGEND-PURE COMPILE HARVEST, one module's (parser-equivalence :gen_pure_fixtures_&lt;module&gt;, 2026-12-21): runs
 * the compile tests of one of legend-pure's published tests-jars, each with its own JUnit 4 lifecycle, under the
 * recording shims ({@code AbstractPureTestWithCoreCompiled} re-declared, {@code RecordingPureRuntime}), so every
 * compile a test asks for lands in {@link PureCompileRecorder}'s dump with legend-pure's own outcome.
 *
 * <pre>
 *   PureCompileHarvest &lt;dump&gt; &lt;the tests-jar's list (java_jars, exec paths)&gt; &lt;class-name prefix&gt;...
 * </pre>
 *
 * <p>Unlike the engine harvest's shims, these record and assert nothing of their own: the tests run as upstream runs
 * them, their own assertions included, against the real runtime. So a test that fails is a harvest that changed an
 * answer, or a test this build cannot run: either way the dump is not the module's, and the program fails, naming the
 * tests. DETERMINISTIC: the classes run in name order, and JUnit 4 orders a class's methods by its fixed rule.
 *
 * <p>The module's class path is its own (one program a module, :pure_harvest_lib_&lt;module&gt;): the code
 * repositories legend-pure's runtime loads are the ones its class path holds, as in the module's own Maven build.
 *
 * <p>THEN EACH MODEL AGAIN, ALONE ({@link #replay}): legend-pure reports the first of a model's errors it meets, and
 * which one it meets first can change from run to run (measured 2026-12-21: of 2,018 models, two harvests answered
 * three with another error of the same model inside the tests, and a fixed identity-hash sequence did not settle it;
 * compiled alone in a runtime the test base's default set-up builds, all of m3-core's 1,300 but one answered the same
 * in two runs, and that one, a function defined twice, names either definition). So after the tests every distinct
 * model is compiled again, alone, until it compiles (a model that does has no error to choose) or {@value #REPLAYS}
 * times, and the snapshot keeps the least of those answers that give the test's verdict ({@link PureCompileSnapshot}):
 * an answer that names one of two errors at random is the same least one on all but one run in 2^{@value #REPLAYS} of
 * them. These compiles are recorded as the test {@code (replay)}.
 */
public final class PureCompileHarvest
{
    private PureCompileHarvest()
    {
    }

    /** How many times a refused model is compiled again, alone, after the tests (see the class). */
    static final int REPLAYS = 12;

    public static void main(String[] args) throws Exception
    {
        if (args.length < 3)
        {
            throw new IllegalArgumentException("usage: PureCompileHarvest <dump> <tests-jar list> <class prefix>...");
        }
        Path dump = Path.of(args[0]);
        Files.writeString(dump, "", StandardCharsets.UTF_8);
        // before PureCompileRecorder loads: it reads the dump's path once
        System.setProperty("pure.fixture.dump", dump.toString());
        requireShims();

        List<String> jars = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(args[1]), StandardCharsets.UTF_8))
        {
            if (!line.isBlank())
            {
                jars.add(line.strip());
            }
        }
        if (jars.size() != 1)
        {
            throw new IllegalStateException("expected the module's tests-jar, declared, found " + jars);
        }
        List<String> prefixes = List.of(args).subList(2, args.length);
        List<String> names = testClasses(jars.get(0), prefixes);

        JUnitCore junit = new JUnitCore();
        junit.addListener(new RunListener()
        {
            @Override
            public void testStarted(Description test)
            {
                PureCompileRecorder.running(test.getClassName() + "#" + test.getMethodName());
            }

            @Override
            public void testFinished(Description test)
            {
                PureCompileRecorder.running(test.getClassName() + "#(class)");
            }
        });
        int classes = 0;
        int tests = 0;
        List<String> failed = new ArrayList<>();
        long start = System.nanoTime();
        for (String name : names)
        {
            Class<?> c = Class.forName(name);
            if (c.isInterface() || Modifier.isAbstract(c.getModifiers()))
            {
                continue;
            }
            classes++;
            PureCompileRecorder.running(name + "#(class)");
            long a = System.nanoTime();
            Result result = junit.run(Request.aClass(c));
            tests += result.getRunCount();
            for (Failure f : result.getFailures())
            {
                failed.add(f.getTestHeader() + ": " + String.valueOf(f.getMessage()).replace('\n', ' '));
            }
            System.out.printf(Locale.ROOT, "   %s: %d tests, %d failed, %.1f s%n", name, result.getRunCount(),
                    result.getFailureCount(), (System.nanoTime() - a) / 1e9);
        }
        System.out.printf(Locale.ROOT, "@@ %s: %d classes, %d tests, %d compiles recorded, %.0f s%n",
                Path.of(jars.get(0)).getFileName(), classes, tests, PureCompileRecorder.compiles(),
                (System.nanoTime() - start) / 1e9);
        if (classes == 0 || PureCompileRecorder.compiles() == 0)
        {
            throw new IllegalStateException("the harvest ran no compile test under " + prefixes + ": the prefixes, or"
                    + " the tests-jar, are not the module's");
        }
        if (!failed.isEmpty())
        {
            throw new IllegalStateException(failed.size() + " of legend-pure's own tests failed under the harvest (it"
                    + " changed an answer, or this build cannot run them):\n  " + String.join("\n  ", failed));
        }
        long replayed = System.nanoTime();
        int[] counts = replay(dump);
        System.out.printf(Locale.ROOT, "@@ replayed %d distinct models, the refused %d times each (%d runtimes rebuilt"
                + " after an unload failed), %.0f s%n", counts[0], REPLAYS, counts[1],
                (System.nanoTime() - replayed) / 1e9);
    }

    /** Every distinct model of the dump (its sources by id and text; the first time a test compiled it), compiled
     *  again, alone, until it compiles or {@link #REPLAYS} times, in a runtime the test base's default set-up builds;
     *  recorded as the test {@code (replay)}. Its sources are deleted after each; a runtime whose unload fails is
     *  built again. Returns the models replayed and the runtimes rebuilt. */
    private static int[] replay(Path dump) throws Exception
    {
        ObjectMapper json = new ObjectMapper();
        Map<String, List<String[]>> models = new LinkedHashMap<>();
        for (String line : Files.readAllLines(dump, StandardCharsets.UTF_8))
        {
            JsonNode row = json.readTree(line);
            List<String[]> sources = new ArrayList<>();
            TreeMap<String, String> byId = new TreeMap<>();
            for (JsonNode source : row.get("sources"))
            {
                sources.add(new String[] {source.get("id").asText(), source.get("text").asText()});
                byId.put(source.get("id").asText(), source.get("text").asText());
            }
            if (!sources.isEmpty())
            {
                models.putIfAbsent(byId.toString(), sources);
            }
        }
        int distinct = models.size();
        PureCompileRecorder.running("(replay)");
        PureRuntime runtime = freshRuntime();
        int rebuilt = 0;
        for (int pass = 0; pass < REPLAYS; pass++)
        {
            for (Iterator<List<String[]>> left = models.values().iterator(); left.hasNext();)
            {
                List<String[]> sources = left.next();
                boolean compiled = false;
                try
                {
                    for (String[] source : sources)
                    {
                        runtime.createInMemorySource(source[0], source[1]);
                    }
                    runtime.compile();
                    compiled = true;
                }
                catch (RuntimeException | StackOverflowError recorded)
                {
                    // PureCompileRecorder wrote what it was
                }
                try
                {
                    for (String[] source : sources)
                    {
                        runtime.delete(source[0]);
                    }
                    runtime.compile();
                }
                catch (RuntimeException | StackOverflowError unload)
                {
                    AbstractPureTestWithCoreCompiled.tearDownRuntime();
                    runtime = freshRuntime();
                    rebuilt++;
                }
                if (compiled)
                {
                    left.remove();
                }
            }
        }
        AbstractPureTestWithCoreCompiled.tearDownRuntime();
        return new int[] {distinct, rebuilt};
    }

    /** The runtime the test base's default set-up builds ({@code setUpRuntime()}: the class path's repositories, the
     *  platform loaded from its jars), read from the base's field. */
    private static PureRuntime freshRuntime() throws ReflectiveOperationException
    {
        AbstractPureTestWithCoreCompiled.setUpRuntime();
        Field field = AbstractPureTestWithCoreCompiled.class.getDeclaredField("runtime");
        field.setAccessible(true);
        return (PureRuntime) field.get(null);
    }

    /** The tests-jar's classes named {@code Test*} under the prefixes, in name order. */
    private static List<String> testClasses(String jar, List<String> prefixes) throws IOException
    {
        List<String> out = new ArrayList<>();
        try (JarFile file = new JarFile(jar))
        {
            Enumeration<JarEntry> entries = file.entries();
            while (entries.hasMoreElements())
            {
                String entry = entries.nextElement().getName();
                if (!entry.endsWith(".class") || entry.contains("$"))
                {
                    continue;
                }
                String name = entry.substring(0, entry.length() - ".class".length()).replace('/', '.');
                if (name.substring(name.lastIndexOf('.') + 1).startsWith("Test") && prefixes.stream().anyMatch(name::startsWith))
                {
                    out.add(name);
                }
            }
        }
        out.sort(null);
        return out;
    }

    /** The recording shims are the classes that load: each from the jar PureCompileRecorder comes from
     *  (:pure_harvest_shims), never the tests-jar's own class of the same name, which records nothing. Loaded, not
     *  initialized. */
    private static void requireShims() throws ClassNotFoundException
    {
        ClassLoader loader = PureCompileHarvest.class.getClassLoader();
        Object shims = Class.forName("com.legend.equivalence.harvest.PureCompileRecorder", false, loader)
                .getProtectionDomain().getCodeSource().getLocation();
        for (String shim : List.of(
                "org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled",
                "org.finos.legend.pure.m3.serialization.runtime.RecordingPureRuntime"))
        {
            Object from = Class.forName(shim, false, loader).getProtectionDomain().getCodeSource().getLocation();
            if (!shims.equals(from))
            {
                throw new IllegalStateException(shim + " loads from " + from + ", not the shims' jar " + shims
                        + ": the harvest would record nothing (put :pure_harvest_shims first on the class path)");
            }
        }
    }
}
