p='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/main/java/com/legend/compiler/spec/BodyBuilder.java'
s=open(p,encoding='utf-8').read()
i=s.index("    public SetNode linked("); i=s.rfind("    /**",0,i); j=s.index("\n    }\n",i)+7
print(s[i:j])
s=s[:i]+'''    /**
     * What an association's function says: which rows of {@code firstRows}, of the end the function's first parameter
     * is, go with which of {@code secondRows}.
     */
    public SetNode linked(SetNode firstRows, SetNode secondRows, BinaryOperator<SetNode> on) {
        return linked(firstRows, secondRows, ofTwo("srcRow", "tgtRow", on));
    }

    /** {@link #linked}, by a condition a person wrote, whose own variables none of the rows' names can be. */
    public SetNode linkedAsWritten(SetNode firstRows, SetNode secondRows, BinaryOperator<SetNode> on) {
        return linked(firstRows, secondRows, ofTwo(own("srcRow"), own("tgtRow"), on));
    }

    /** The same of the instances the sets {@code firstSet} and {@code secondSet} build. */
    public SetNode linkedAsWritten(String firstSet, String secondSet, BinaryOperator<SetNode> on) {
        return linked(text(firstSet), text(secondSet), ofTwo(own("srcRow"), own("tgtRow"), on));
    }

    private SetNode linked(SetNode first, SetNode second, SetNode.Lambda on) {
        return exact(Pure.Lite.LEGACY_ASSOC_PREDICATE, parameter("a"), parameter("b"), first, second, on);
    }

'''+s[j:].lstrip('\n')
def r(a,b):
    global s
    assert s.count(a)==1,(s.count(a),a[:100]); s=s.replace(a,b)
# values: a parameter, a choice that raises, an object handed on, a view with more reads
i=s.index("    public SetNode read(SetNode from, String name) {"); i=s.rfind("    /**",0,i) if s.rfind("    /**",0,i)>s.rfind("}\n",0,i) else i
s=s[:i]+'''    /** A parameter of the function. */
    public SetNode parameter(String name) {
        return new SetNode.Row(name);
    }

'''+s[i:]
i=s.index("    public SetNode cast(SetNode value, String type) {"); k=s.rfind("    /**",0,i); i=k if k>s.rfind("}\n",0,i) else i
s=s[:i]+'''    /** {@link #choice}, which raises {@code message} where {@code condition} is not; {@code instance}: a value of the
     *  type it would have. */
    public SetNode choiceOrRaise(SetNode condition, SetNode then, String message, SetNode instance) {
        return call("if", condition, ofNone(then),
                new SetNode.Lambda(List.of(), List.of(call("fail", text(message)), instance)));
    }

'''+s[i:]
i=s.index("    public SetNode.View whole(SetNode row) {"); k=s.rfind("    /**",0,i); i=k if k>s.rfind("}\n",0,i) else i
s=s[:i]+'''    /**
     * {@code value} handed to the set {@code setId}, which builds an instance of {@code classFqn} from it, for
     * {@code property} of {@code mapping}. {@code given}: the classes the set builds from, by which the value is
     * checked, none where that is not known; {@code union}: the set is one of several.
     */
    public SetNode handed(SetNode value, String classFqn, String setId, String mapping, String property,
            List<String> given, boolean union) {
        return new SetNode.Handed(classFqn, value, setId,
                given.isEmpty() ? null : new SetNode.Handoff(mapping, property, given, union));
    }

'''+s[i:]
open(p,'w',encoding='utf-8').write(s)
