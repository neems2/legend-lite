// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package org.finos.legend.pure.m3.serialization.runtime;

import com.legend.equivalence.harvest.PureCompileRecorder;
import org.eclipse.collections.api.tuple.Pair;
import org.finos.legend.pure.m3.SourceMutation;
import org.finos.legend.pure.m3.coreinstance.CoreInstanceFactoryRegistry;
import org.finos.legend.pure.m3.serialization.filesystem.usercodestorage.MutableRepositoryCodeStorage;
import org.finos.legend.pure.m3.serialization.runtime.cache.VoidPureGraphCache;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * THE LEGEND-PURE COMPILE HARVEST'S RUNTIME (parser-equivalence :pure_harvest_shims, 2026-12-21): legend-pure's own
 * {@link PureRuntime}, observed. Every compile a test asks for -- {@code compileTestSource}, a {@code runtime.compile()}
 * after {@code createInMemorySource}, a {@code RuntimeTestScriptBuilder} step -- reaches {@link #compile()} or
 * {@link #createInMemoryAndCompile(Iterable)}; each records the model it compiles (the test's sources live then, in the
 * order the test created them) with legend-pure's own outcome ({@link PureCompileRecorder}), then returns or throws
 * exactly what upstream's would. The platform's sources, and the extra source a test class compiles with it, are no
 * test's model: they are registered before {@link #markBaseline()}.
 *
 * <p>In {@code PureRuntime}'s package because its constructor is package-private; the shadowed test base
 * ({@code org.finos.legend.pure.m3.tests.AbstractPureTestWithCoreCompiled}) builds it with the settings it gave
 * {@code PureRuntimeBuilder}, whose {@code build()} adds nothing else when no compiler event handler is registered.
 */
public class RecordingPureRuntime extends PureRuntime
{
    /** Each user source id, by the order the test created it (a source deleted and created again goes last). */
    private final Map<String, Integer> created = new LinkedHashMap<>();
    private int next;
    /** The source ids registered when the platform finished loading; null until then (nothing is recorded). */
    private Set<String> baseline;

    public RecordingPureRuntime(MutableRepositoryCodeStorage codeStorage, PureRuntimeStatus status, Message message,
                                CoreInstanceFactoryRegistry registry, boolean transactional, RuntimeOptions options)
    {
        // what PureRuntimeBuilder passes for the settings the test base gives it: no cache, no fork-join pool of its
        // own, the fast compiler, no executed-test tracker
        super(codeStorage, VoidPureGraphCache.VOID_PURE_GRAPH_CACHE, status, message, registry, null, transactional,
                true, null, options);
    }

    /** The platform, and the class's extra source, are loaded: what is registered now is no test's model. */
    public void markBaseline()
    {
        this.baseline = new HashSet<>(getSourceRegistry().getSourceIds().toList());
    }

    @Override
    public Source createInMemorySource(String id, String content)
    {
        this.created.putIfAbsent(id, this.next++);
        return super.createInMemorySource(id, content);
    }

    @Override
    public void delete(String sourceId, boolean logical)
    {
        this.created.remove(sourceId);
        super.delete(sourceId, logical);
    }

    @Override
    public void move(String sourceId, String destinationId)
    {
        Integer order = this.created.remove(sourceId);
        if (order != null)
        {
            this.created.put(destinationId, order);
        }
        super.move(sourceId, destinationId);
    }

    @Override
    public SourceMutation compile()
    {
        if (this.baseline == null)
        {
            return super.compile();
        }
        // compile() compiles every registered source not compiled yet: the model is every user source
        return PureCompileRecorder.observe(live(true), super::compile);
    }

    @Override
    public SourceMutation createInMemoryAndCompile(Iterable<? extends Pair<String, String>> inMemory)
    {
        if (this.baseline == null)
        {
            return super.createInMemoryAndCompile(inMemory);
        }
        // upstream compiles only the sources given (a source registered and never compiled stays out): the model is
        // the user sources the graph holds, and these
        Map<String, String> model = live(false);
        for (Pair<String, String> source : inMemory)
        {
            model.remove(source.getOne());
            model.put(source.getOne(), source.getTwo());
        }
        return PureCompileRecorder.observe(model, () -> super.createInMemoryAndCompile(inMemory));
    }

    /** The user sources registered now, by id, in the order the test created them (a source this runtime did not
     *  create, by id, after them); with {@code includeUncompiled}, the sources not compiled yet too. */
    private Map<String, String> live(boolean includeUncompiled)
    {
        List<Source> sources = new ArrayList<>();
        for (Source source : getSourceRegistry().getSources())
        {
            if (!this.baseline.contains(source.getId()) && (includeUncompiled || source.isCompiled()))
            {
                sources.add(source);
            }
        }
        sources.sort(Comparator.comparing((Source s) -> this.created.getOrDefault(s.getId(), Integer.MAX_VALUE))
                .thenComparing(Source::getId));
        Map<String, String> out = new LinkedHashMap<>();
        for (Source source : sources)
        {
            out.put(source.getId(), source.getContent());
        }
        return out;
    }
}
