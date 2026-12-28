import sys; sys.path.insert(0,'/tmp/claude-0/s/042001204567/scratchpad/s6/s2')
from lib import *
p=F('JoinChainEmission')
p.r('''            if (p.groupKeys != null && emitNavigate && several == null) {
                joinCond = GroupBySynthesis.overKeys(joinCond, p.main.table(), p.groupKeys, propName,
                        Objects.requireNonNull(md));
                linked = true;
            }
''','''            if (p.groupKeys != null && emitNavigate && several == null) {
                link = joinCond;
                joinCond = GroupBySynthesis.overKeys(joinCond, p.main.table(), p.groupKeys);
            }
''')
p.r('''        boolean linked = false;
''','''        RelationalOperation link = null;
''')
p.r('''        if (pipeline != null && pipeline.groupKeys != null && !linked) {
            throw new NotImplementedException("~groupBy Join PM '" + propName + "' did not emit a single navigate step;"
                    + " mapping=" + Objects.requireNonNull(md).qualifiedName());
        }
''','''        if (pipeline != null && pipeline.groupKeys != null) {
            GroupBySynthesis.requireKeys(link, pipeline.main.table(), pipeline.groupKeys, propName,
                    Objects.requireNonNull(md));
        }
''')
p.save()
p=F('GroupBySynthesis')
i=p.s.index("    /** The condition {@code on} of a link of a grouped set, over the grouped rows:"); j=p.s.index("        return on.mapChildren(o -> overKeys(o, table, keys, property, md));\n    }\n\n",i)
j=p.s.index("    }\n\n",j)+7
p.s=p.s[:i]+'''    /** The condition {@code on} of a link of a grouped set, over the grouped rows: a column of the set's {@code table}
     *  is read by the name its key has in them. One that is no key keeps its own: {@link #requireKeys} refuses it. */
    static RelationalOperation overKeys(RelationalOperation on, String table, Map<String, String> keys) {
        return on instanceof RelationalOperation.ColumnRef c && isOf(c, table)
                ? new RelationalOperation.ColumnRef(c.databaseName(), c.table(),
                        keys.getOrDefault(c.column(), c.column()))
                : on.mapChildren(o -> overKeys(o, table, keys));
    }

    /** Refuses the link {@code property} of a grouped set unless one join wrote it, on the condition {@code on}, and
     *  every column that one reads of the set's {@code table} is a key. */
    static void requireKeys(@com.legend.base.Nullable RelationalOperation on, String table, Map<String, String> keys,
            @com.legend.base.Nullable String property, ResolvedMapping md) {
        if (on == null) {
            throw new NotImplementedException("~groupBy Join PM '" + property
                    + "' did not emit a single navigate step; mapping=" + md.qualifiedName());
        }
        if (on instanceof RelationalOperation.ColumnRef c && isOf(c, table) && !keys.containsKey(c.column())) {
            throw new NotImplementedException("~groupBy Join PM '" + property + "' joins on column '" + c.column()
                    + "', which is not a ~groupBy key — a grouped set cannot be navigated on a non-key; mapping="
                    + md.qualifiedName());
        }
        on.mapChildren(o -> {
            requireKeys(o, table, keys, property, md);
            return o;
        });
    }

    private static boolean isOf(RelationalOperation.ColumnRef column, String table) {
        return MappingNormalizer.canonicalTable(column.table()).equals(table);
    }

'''+p.s[j:]
p.save()
