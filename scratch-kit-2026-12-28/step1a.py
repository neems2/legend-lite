import sys
def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:90])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
# the node
sub('model/SetNode.java',[
('''            case Row ignored -> List.of();
            case Lambda lambda -> lambda.body();''','''            case Unsupported ignored -> List.of();
            case Row ignored -> List.of();
            case Lambda lambda -> lambda.body();'''),
('''    /** A variable, by the name its binder gives it: a row, nearly always. */
''','''    /** The value of a line lite cannot write, {@code gap} saying what of it: the line's property is refused with it
     *  where a query reads the property, and the set's others stand. */
    record Unsupported(com.legend.error.NotImplementedException gap) implements SetNode {
        public Unsupported {
            Objects.requireNonNull(gap, "gap");
        }
    }

    /** A variable, by the name its binder gives it: a row, nearly always. */
'''),
])
sub('compiler/spec/SetTyper.java',[
('''            case SetNode.Text text -> new TypedCString(''','''            case SetNode.Unsupported line -> throw line.gap();
            case SetNode.Text text -> new TypedCString('''),
])
# the pipeline
sub('normalizer/Pipeline.java',[
('''    String slotAfter(''','''    String slotAfter('''),
])
