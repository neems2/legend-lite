W='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/main/java/com/legend/normalizer/SetWalk.java'
s=open(W,encoding='utf-8').read()
def r(a,b):
    global s
    assert s.count(a)==1,(s.count(a),a[:80]); s=s.replace(a,b)
r('''            } catch (NotImplementedException gap) {
                if (p == null || rcm.distinct()) {
                    throw gap;
                }
                p.unreached(chain, gap);
''','''            } catch (NotImplementedException gap) {
                if (p == null || rcm.distinct() || grouped) {
                    throw gap;
                }
                p.unreached(chain, gap);
''')
r('''    /** Lite cannot write {@code pm}: its property is refused with {@code gap}, where a query reads it. But the rows of
     *  a {@code ~distinct} set are told apart by what its lines read, so without one they are not known. */
    private void unwritten(PropertyMapping pm, NotImplementedException gap) {
        if (p == null || rcm.distinct()) {
            throw gap;
        }
        p.unwritten(pm, gap);
    }
''','''    /** Lite cannot write {@code pm}: its property is refused with {@code gap}, where a query reads it. But the rows of
     *  a {@code ~distinct} set are told apart by what its lines read, and a group's aggregates are of the rows the joins
     *  under the grouping make, whichever line takes them: without such a line, the others' values are not known. */
    private void unwritten(PropertyMapping pm, NotImplementedException gap) {
        if (p == null || rcm.distinct() || !rcm.groupBy().isEmpty() && joinsUnderAGrouping(pm)) {
            throw gap;
        }
        p.unwritten(pm, gap);
    }

    /** Whether {@code pm}, a line of a {@code ~groupBy} set, takes a join under the grouping. A class's line navigates
     *  the grouped rows instead; the lines an Inline takes in are another set's, and are not asked. */
    private static boolean joinsUnderAGrouping(PropertyMapping pm) {
        return switch (pm) {
            case PropertyMapping.JoinTerminalColumn ignored -> true;
            case PropertyMapping.InlineEmbedded ignored -> true;
            case PropertyMapping.Expression line -> navigates(line.expression());
            case PropertyMapping.EnumeratedExpression line -> navigates(line.expression());
            case PropertyMapping.LocalProperty local -> joinsUnderAGrouping(local.body());
            case PropertyMapping.Embedded block ->
                    block.propertyMappings().stream().anyMatch(SetWalk::joinsUnderAGrouping);
            case PropertyMapping.OtherwiseEmbedded block ->
                    block.embedded().stream().anyMatch(SetWalk::joinsUnderAGrouping);
            case PropertyMapping.Column ignored -> false;
            case PropertyMapping.EnumeratedColumn ignored -> false;
            case PropertyMapping.Join ignored -> false;
        };
    }

    private static boolean navigates(RelationalOperation op) {
        for (RelationalOperation part : op.descendants()) {
            if (part instanceof RelationalOperation.JoinNavigation) {
                return true;
            }
        }
        return false;
    }
''')
open(W,'w',encoding='utf-8').write(s)
