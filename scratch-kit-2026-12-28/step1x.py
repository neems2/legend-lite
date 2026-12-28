def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
N='core/src/main/java/com/legend/normalizer/'
sub(N+'Pipeline.java',[
('''    /** What lite cannot write of a line's own part of the pipeline: its value is refused with it. Read-only and empty
     *  until {@link #unwritten} records one. */
    Map<PropertyMapping, com.legend.error.NotImplementedException> unwritten = Map.of();
    /** What lite cannot write of a hop an expression takes: what reads past it is refused with it. Read-only and
     *  empty until {@link #unreached} records one. */
    private Map<Step, com.legend.error.NotImplementedException> unreached = Map.of();
''','''    /** What lite cannot write of a line's own part of the pipeline: its value is refused with it. */
    private final Map<PropertyMapping, com.legend.error.NotImplementedException> unwritten =
            new java.util.IdentityHashMap<>(1);
    /** What lite cannot write of a hop an expression takes: what reads past it is refused with it. */
    private final Map<Step, com.legend.error.NotImplementedException> unreached = new java.util.HashMap<>(0);
'''),
('''        if (unwritten.isEmpty()) {
            unwritten = new java.util.IdentityHashMap<>();
        }
        unwritten.putIfAbsent(pm, gap);
    }
''','''        unwritten.putIfAbsent(pm, gap);
    }

    /** What lite could not write of line {@code pm}'s own part of the pipeline; null where it wrote it. */
    @com.legend.base.Nullable com.legend.error.NotImplementedException gapOf(PropertyMapping pm) {
        return unwritten.isEmpty() ? null : unwritten.get(pm);
    }
'''),
('''                if (unreached.isEmpty()) {
                    unreached = new java.util.HashMap<>();
                }
                unreached.putIfAbsent(step, gap);
''','''                unreached.putIfAbsent(step, gap);
'''),
])
sub(N+'SetWalk.java',[
("w.pipeline().unwritten.containsKey(pm)) ? w : null;","w.pipeline().gapOf(pm) != null) ? w : null;"),
("NotImplementedException gap = w == null ? null : w.pipeline().unwritten.get(pm);","NotImplementedException gap = w == null ? null : w.pipeline().gapOf(pm);"),
])
sub('core/src/main/java/com/legend/model/MappingDefinition.java',[
("            withheld = java.util.Set.copyOf(withheld);\n",
 "            withheld = withheld.isEmpty() ? java.util.Set.of()\n"
 "                    : java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(withheld));\n"),
])
