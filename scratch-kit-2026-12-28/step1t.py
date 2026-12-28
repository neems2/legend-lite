def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('core/src/main/java/com/legend/normalizer/Pipeline.java',[
('''    /** What lite cannot write of a chain an expression takes: what reads the chain is refused with it. Read-only and
     *  empty until {@link #unreached} records one. */
    private Map<Written, com.legend.error.NotImplementedException> unreached = Map.of();
''','''    /** What lite cannot write of a hop an expression takes: what reads past it is refused with it. Read-only and
     *  empty until {@link #unreached} records one. */
    private Map<Step, com.legend.error.NotImplementedException> unreached = Map.of();
'''),
('''    /** An expression over the rows takes {@code chain}, which lite cannot write. */
    void unreached(ResolvedSet.Chain chain, com.legend.error.NotImplementedException gap) {
        if (unreached.isEmpty()) {
            unreached = new java.util.HashMap<>();
        }
        unreached.putIfAbsent(written(chain), gap);
    }
''','''    /** An expression over the rows takes {@code chain}, whose first hop that has no slot is one lite cannot write. */
    void unreached(ResolvedSet.Chain chain, com.legend.error.NotImplementedException gap) {
        navigates(chain);
        String slot = null;
        for (IndexedJoin join : chain.joins()) {
            Step step = new Step(slot, join);
            slot = slotOfStep.get(step);
            if (slot == null) {
                if (unreached.isEmpty()) {
                    unreached = new java.util.HashMap<>();
                }
                unreached.putIfAbsent(step, gap);
                return;
            }
        }
    }
'''),
('''     * A chain that was never carried is loud: read by its name it would bind another chain's slot.
     */
    String slotAfter(ResolvedSet.Chain chain, int hops) {
        String slot = null;
        for (int at = 0; at < hops; at++) {
            slot = at < chain.joins().size() ? slotOfStep.get(new Step(slot, chain.joins().get(at))) : null;
            if (slot == null) {
                throw notHoisted(chain.written());
            }
        }
''','''     * A chain that was never carried is loud: read by its name it would bind another chain's slot. One that stops at
     * a hop lite cannot write is refused with that hop's reason.
     */
    String slotAfter(ResolvedSet.Chain chain, int hops) {
        String slot = null;
        for (int at = 0; at < hops; at++) {
            if (at == chain.joins().size()) {
                throw chain.refusal() != null ? chain.refusal() : notHoisted(chain.written());
            }
            Step step = new Step(slot, chain.joins().get(at));
            slot = slotOfStep.get(step);
            if (slot == null) {
                com.legend.error.NotImplementedException gap = unreached.get(step);
                throw gap != null ? gap : notHoisted(chain.written());
            }
        }
'''),
('''                Written taken = new Written(db != null ? db : main.db(), chain);
                com.legend.error.NotImplementedException gap = unreached.get(taken);
                if (gap != null) {
                    throw gap;
                }
                ResolvedSet.Chain resolved = java.util.Objects.requireNonNull(navigated.get(taken),
                        "a chain an expression takes is resolved at load");
''','''                ResolvedSet.Chain resolved = java.util.Objects.requireNonNull(
                        navigated.get(new Written(db != null ? db : main.db(), chain)),
                        "a chain an expression takes is resolved at load");
'''),
])
