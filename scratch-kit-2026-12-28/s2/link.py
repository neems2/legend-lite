import sys; sys.path.insert(0,'/tmp/claude-0/s/042001204567/scratchpad/s6/s2')
from lib import *
p=F('JoinChainEmission')
p.r('''            if (p.groupKeys != null) {
                String of = Objects.requireNonNull(md, "a grouped set is a mapping's").qualifiedName();
                if (!emitNavigate || several != null) {
                    throw new NotImplementedException("~groupBy Join PM '" + propName
                            + "' did not emit a single navigate step; mapping=" + of);
                }
                joinCond = GroupBySynthesis.overKeys(joinCond, p.main.table(), p.groupKeys, propName, of);
            }
''','''            if (p.groupKeys != null && emitNavigate && several == null) {
                joinCond = GroupBySynthesis.overKeys(joinCond, p.main.table(), p.groupKeys, propName,
                        Objects.requireNonNull(md));
                linked = true;
            }
''')
p.r('''        boolean held = fromTable != FromTable.NO && mainTable != null;
        for (int i = 0; i < hops.size(); i++) {
''','''        boolean held = fromTable != FromTable.NO && mainTable != null;
        boolean linked = false;
        for (int i = 0; i < hops.size(); i++) {
''')
p.r('''            p.aliasToTargetTable.put(slot, targetTable);
            prevTable = targetTable;
            prevAlias = slot;
        }
    }
''','''            p.aliasToTargetTable.put(slot, targetTable);
            prevTable = targetTable;
            prevAlias = slot;
        }
        if (pipeline != null && pipeline.groupKeys != null && !linked) {
            throw new NotImplementedException("~groupBy Join PM '" + propName + "' did not emit a single navigate step;"
                    + " mapping=" + Objects.requireNonNull(md).qualifiedName());
        }
    }
''')
p.save()
p=F('GroupBySynthesis')
p.r('''            @com.legend.base.Nullable String property, String mapping) {
''','''            @com.legend.base.Nullable String property, ResolvedMapping md) {
''')
p.r('''                        + "', which is not a ~groupBy key — a grouped set cannot be navigated on a non-key; mapping="
                        + mapping);
''','''                        + "', which is not a ~groupBy key — a grouped set cannot be navigated on a non-key; mapping="
                        + md.qualifiedName());
''')
p.r("        return on.mapChildren(o -> overKeys(o, table, keys, property, mapping));","        return on.mapChildren(o -> overKeys(o, table, keys, property, md));")
p.save()
