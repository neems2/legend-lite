import os
R='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/main/java/com/legend/'
files={}
def sub(f,a,b,n=1):
    s=files.get(f) or open(R+f).read()
    assert s.count(a)==n,(f,s.count(a),a[:100]); files[f]=s.replace(a,b)
C='compiler/spec/'
files[C+'BodyNotes.java']='''// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

/**
 * What the type-checker notes of a body as it types it: that it made a node one of the rules of a whole body is of. A
 * body is walked for a rule only where it was noted, so most are walked once, as they are typed. A note may be of a node
 * the body did not keep; each rule keeps its own test of a node and its own refusal.
 */
final class BodyNotes {

    /** A comparison across types ({@link CrossTypeComparisons}). */
    static final int ACROSS_TYPES = 1;
    /** A quantified comparison over a relation ({@link RelationQuantifierChecks}). */
    static final int QUANTIFIED = 2;
    /** A class read through a property of a class ({@link MilestonedEndChecks}). */
    static final int CLASS_READ = 4;

    private BodyNotes() {
    }
}
'''
f=C+'Typer.java'
sub(f,'''    /** {@code call}, the application of {@code chosen} to {@code args} as typed: itself, unless it is a comparison
''','''    /** What was noted of the body being typed ({@link BodyNotes}). */
    private int notes;

    void note(int what) {
        notes |= what;
    }

    int notes() {
        return notes;
    }

    /** What typing a body gave, and what was noted of the body meanwhile ({@link BodyNotes}). */
    record Noted<R>(R typed, int notes) {
    }

    /** {@code body} typed as a body of its own: what is noted is its alone. */
    <R> Noted<R> noting(java.util.function.Supplier<R> body) {
        int around = notes;
        notes = 0;
        try {
            R typed = body.get();
            return new Noted<>(typed, notes);
        } finally {
            notes = around;
        }
    }

    /** {@code read}, noted where it reads a class through a property of a class. */
    private TypedPropertyAccess noted(TypedPropertyAccess read) {
        if (MilestonedEndChecks.reads(read)) {
            note(BodyNotes.CLASS_READ);
        }
        return read;
    }

    /** {@code call}, the application of {@code chosen} to {@code args} as typed: itself, unless it is a comparison
''')
sub(f,'''                || c.callee().definition() == null) {
            return call;
        }
''','''                || c.callee().definition() == null) {
            return call;
        }
        if (RelationQuantifierChecks.reads(c)) {
            note(BodyNotes.QUANTIFIED);
        }
''')
sub(f,'''        EqualityClasses.Crossing c = crossing.get();
        com.legend.compiler.spec.typed.TypedCrossTypeComparison written =
''','''        EqualityClasses.Crossing c = crossing.get();
        note(BodyNotes.ACROSS_TYPES);
        com.legend.compiler.spec.typed.TypedCrossTypeComparison written =
''')
sub(f,'''        TypedPropertyAccess read = new TypedPropertyAccess(source,
                relColName != null ? relColName : ap.property(),
                new ExprType(member.type(), mult));
''','''        TypedPropertyAccess read = noted(new TypedPropertyAccess(source,
                relColName != null ? relColName : ap.property(),
                new ExprType(member.type(), mult)));
''')
sub(f,'''            return new TypedPropertyAccess(source, name, new ExprType(held.type(),
                    compose(source.info().multiplicity(), held.multiplicity())));
''','''            return noted(new TypedPropertyAccess(source, name, new ExprType(held.type(),
                    compose(source.info().multiplicity(), held.multiplicity()))));
''')
sub(f,'''            return new TypedPropertyAccess(elRef, ev.value(), pt);
''','''            return noted(new TypedPropertyAccess(elRef, ev.value(), pt));
''')
f=C+'SpecCompiler.java'
sub(f,'''    /** Of each function whose body holds a node for a rule the compile check walks a body for, which
     *  ({@link BodyScan}). */
    private final Map<TypedFunction, Integer> walkedRules = new IdentityHashMap<>();
''','''    /** What was noted of each function's body as it was typed ({@link BodyNotes}), where anything was. */
    private final Map<TypedFunction, Integer> noted = new IdentityHashMap<>();
''')
sub(f,'''        CompiledFunction cf;
        // a set's function: the one body the typer''','''        Typer.Noted<CompiledFunction> checked;
        // a set's function: the one body the typer''')
sub(f,'''            cf = check(fn, refused, before);
        } catch''','''            checked = typer.noting(() -> check(fn, refused, before));
        } catch''')
sub(f,'''        // error, raised here, once its body is typed whole -- never where the comparison is typed
        int held = BodyScan.scan(cf.body());
        if (held != 0) {
            walkedRules.put(fn, held);
        }
''','''        // error, raised here, once its body is typed whole -- never where the comparison is typed
        CompiledFunction cf = checked.typed();
        if (checked.notes() != 0) {
            noted.put(fn, checked.notes());
            refuseAcrossTypes(cf.body(), checked.notes());
        }
''')
sub(f,'''    /**
     * What stops the writing of {@code fn}, a function lite writes itself''','''    /** Refuses the first comparison across types in {@code body}, of which {@code notes} were taken. */
    private static void refuseAcrossTypes(List<TypedSpec> body, int notes) {
        if ((notes & BodyNotes.ACROSS_TYPES) != 0) {
            CrossTypeComparisons.refuse(body);
        }
    }

    /**
     * What stops the writing of {@code fn}, a function lite writes itself''')
sub(f,'''                        int held = engineOnlyToo ? walkedRules.getOrDefault(tf, 0) : 0;
                        if (held != 0) {
''','''                        int notes = engineOnlyToo ? noted.getOrDefault(tf, 0) : 0;
                        if (notes != 0) {
''')
sub(f,'''                                if ((held & BodyScan.QUANTIFIED) != 0) {
                                    RelationQuantifierChecks''','''                                if ((notes & BodyNotes.QUANTIFIED) != 0) {
                                    RelationQuantifierChecks''')
sub(f,'''                                if ((held & BodyScan.CLASS_READ) != 0) {
                                    ends''','''                                if ((notes & BodyNotes.CLASS_READ) != 0) {
                                    ends''')
sub(f,'''        List<TypedSpec> body = typer.comparing(Typer.Compared.BODY, element, () -> typeQueryBody(code, given));
        int held = BodyScan.scan(body);
        if (legendEnginesRulesToo()) {
            if ((held & BodyScan.QUANTIFIED) != 0) {
                RelationQuantifierChecks.check(body, this);
            }
            if ((held & BodyScan.CLASS_READ) != 0) {
''','''        Typer.Noted<List<TypedSpec>> typed = typer.noting(
                () -> typer.comparing(Typer.Compared.BODY, element, () -> typeQueryBody(code, given)));
        List<TypedSpec> body = typed.typed();
        refuseAcrossTypes(body, typed.notes());
        if (legendEnginesRulesToo()) {
            if ((typed.notes() & BodyNotes.QUANTIFIED) != 0) {
                RelationQuantifierChecks.check(body, this);
            }
            if ((typed.notes() & BodyNotes.CLASS_READ) != 0) {
''')
f=C+'BodyBuilder.java'
s=open(R+f).read(); a=s.index('    /** What the writing of one body leaves for the bodies written after it'); b=s.index('    }\n',a)+6
files[f]=s[:a]+'''    /** What the writing of one body leaves for those written after it ({@link BodyWriter#after}): {@code parts}, its
     *  writer's own, and what was noted of the body they are of ({@link BodyNotes}). */
    record Left(Object parts, int notes) {
    }
'''+s[b:]
open('/dev/null','w')
sub(f,'''        this.before = before;
''','''        this.before = before;
        if (before != null) {
            t.note(before.notes());
        }
''')
sub(f,'''    public @Nullable Left before() {
        return before;
    }
''','''    public @Nullable Object before() {
        return before == null ? null : before.parts();
    }
''')
sub(f,'''    /** Leaves {@code left} for the bodies written after this one. */
    public void leave(Left left) {
        leaves = left;
    }
''','''    /** Leaves {@code parts} for the bodies written after this one, now written. */
    public void leave(Object parts) {
        leaves = new Left(parts, t.notes());
    }
''')
sub('normalizer/SetWalk.java','final class SetWalk implements BodyBuilder.Left {','final class SetWalk {')
for f,s in files.items(): open(R+f,'w').write(s)
os.remove(R+C+'BodyScan.java')
print('ok')
