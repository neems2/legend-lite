import sys; sys.path.insert(0,'/tmp/claude-0/s/042001204567/scratchpad/s6/s2')
from lib import *
p=F('GroupBySynthesis')
p.r('''                workedOut[i] = workedOut[i] == null ? null
                        : overGroup(workedOut[i], columns.get(i).name(), viewName, keys, keyNames, call -> {
                            String own = fresh("a" + aggregates.size(), names);
                            aggregates.add(aggregate(b, own, call, over, false));
                            return own;
                        });
''','''                RelationalOperation op = workedOut[i];
                if (op != null) {
                    workedOut[i] = overGroup(op, columns.get(i).name(), viewName, keys, keyNames, call -> {
                        String own = fresh("a" + aggregates.size(), names);
                        aggregates.add(aggregate(b, own, call, over, false));
                        return own;
                    });
                }
''')
p.save()
p=F('XStorePureEnds')
p.r('''            // (a variable that is not its row whole is itself alone)
            Side rowA = side(va, ofA);
            Side rowB = side(vb, ofB);
            boolean wholeA = rowA != null && rowA.whole();
            boolean wholeB = rowB != null && rowB.whole();
            return wholeA && wholeB ? rowA.first() == rowB.first() : wholeA == wholeB && va.name().equals(vb.name());
''','''            Side rowA = side(va, ofA);
            Side rowB = side(vb, ofB);
            if (rowA != null && rowB != null && rowA.whole() && rowB.whole()) {
                return rowA.first() == rowB.first();
            }
            // a variable that is not its row whole is itself alone
            return (rowA != null && rowA.whole()) == (rowB != null && rowB.whole()) && va.name().equals(vb.name());
''')
p.save()
