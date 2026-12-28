def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('Routes.java',[
(''' * @param gap     a gap of lite's that ends the routes: a property routed under two classes, or one whose class is
 *                mapped by an inheritance set some member of which lite cannot stack
 * @param refusal an Inline splice that returns to itself
 */
record Routes(Map<String, Several> several, Map<String, String> dropped, @Nullable String gap,
        @Nullable String refusal) {

    static final Routes NONE = new Routes(Map.of(), Map.of(), null, null);
''',''' * @param gaps    the properties lite cannot route, each with why: one routed under two classes, or one whose class is
 *                mapped by an inheritance set some member of which lite cannot stack
 * @param refusal an Inline splice that returns to itself
 */
record Routes(Map<String, Several> several, Map<String, String> dropped, Map<String, String> gaps,
        @Nullable String refusal) {

    static final Routes NONE = new Routes(Map.of(), Map.of(), Map.of(), null);
'''),
('''     * name no set. {@code targets}: the class each property holds, where the model has it.
     */
    static Routes of(Map<String, List<Way>> named, Map<String, List<ResolvedSet.Chain>> unnamed,
            Map<String, String> targets, ResolvedMapping md, ModelBuilder model) {
        Map<String, Several> several = new LinkedHashMap<>();
        Map<String, String> dropped = new LinkedHashMap<>();
        for (Map.Entry<String, List<Way>> routed : named.entrySet()) {
            String property = routed.getKey();
''','''     * name no set. {@code targets}: the class each property holds, where the model has it. {@code twoClasses}: the
     * properties routed under two classes, each with why it is not routed.
     */
    static Routes of(Map<String, List<Way>> named, Map<String, List<ResolvedSet.Chain>> unnamed,
            Map<String, String> targets, Map<String, String> twoClasses, ResolvedMapping md, ModelBuilder model) {
        Map<String, Several> several = new LinkedHashMap<>();
        Map<String, String> dropped = new LinkedHashMap<>();
        Map<String, String> gaps = new LinkedHashMap<>(twoClasses);
        for (Map.Entry<String, List<Way>> routed : named.entrySet()) {
            String property = routed.getKey();
            if (twoClasses.containsKey(property)) {
                continue;
            }
'''),
('''                if (found.gap() != null) {
                    return new Routes(several, dropped, found.gap(), null);
                }
''','''                if (found.gap() != null) {
                    gaps.put(property, found.gap());
                    continue;
                }
'''),
('''        return several.isEmpty() && dropped.isEmpty() ? NONE : new Routes(several, dropped, null, null);
''','''        return several.isEmpty() && dropped.isEmpty() && gaps.isEmpty() ? NONE
                : new Routes(several, dropped, gaps, null);
'''),
])
sub('ResolvedSet.java',[
('''     * it. {@code properties}: the routed ones; the fallback of an Otherwise block routes its property. {@code gap}:
     * why the routes are a gap of lite's (a property routed under two classes; routes are keyed by property name),
     * the properties as far as they were gathered. {@code refusal}: an Inline splice that returns to itself.
     * {@code top}: the class the set's own lines were gathered under; {@code under}: the classes the lines below
     * them were.
     */
    record Routed(Set<String> properties, @Nullable String gap, @Nullable String refusal, String top,
            Set<String> under) {
        /** Of lines that route nothing. */
        static final Routed NONE = new Routed(Set.of(), null, null, "", Set.of());
''','''     * it. {@code properties}: the routed ones; the fallback of an Otherwise block routes its property.
     * {@code twoClasses}: whether one is routed under two classes, a gap of lite's (routes are keyed by property
     * name). {@code refusal}: an Inline splice that returns to itself.
     * {@code top}: the class the set's own lines were gathered under; {@code under}: the classes the lines below
     * them were.
     */
    record Routed(Set<String> properties, boolean twoClasses, @Nullable String refusal, String top,
            Set<String> under) {
        /** Of lines that route nothing. */
        static final Routed NONE = new Routed(Set.of(), false, null, "", Set.of());
'''),
('''            return gap == null && refusal == null && !under.contains(top) && !under.contains(cls);
''','''            return !twoClasses && refusal == null && !under.contains(top) && !under.contains(cls);
'''),
('''     * spliced set's lines in their place, and nothing more once they are a gap or refused. A line no query reads
''','''     * spliced set's lines in their place, and nothing more once they are refused. A line no query reads
'''),
('''        private @Nullable String gap;
        private @Nullable String refusal;
        /** The routes of every line''','''        /** The properties routed under two classes, each with the refusal of what reads it. */
        private final Map<String, String> twoClasses = new java.util.HashMap<>(0);
        private @Nullable String refusal;
        /** The routes of every line'''),
('''        private boolean ended() {
            return gap != null || refusal != null;
        }

''',''),
('''                copy.gap = gap;
                copy.refusal = refusal;
''','''                copy.twoClasses.putAll(twoClasses);
                copy.refusal = refusal;
'''),
('''            if (!read || ended()) {
                return;
            }
''','''            if (!read || refusal != null) {
                return;
            }
'''),
('''            } else if (!prior.equals(owner)) {
                gap = UnionSynthesis.routedUnderTwoOwners(property, prior, owner, mapping);
            }
''','''            } else if (!prior.equals(owner)) {
                twoClasses.putIfAbsent(property,
                        UnionSynthesis.routedUnderTwoOwners(property, prior, owner, mapping));
            }
'''),
('''            if (!ended()) {
                unnamed.add(line);
            }
''','''            if (refusal == null) {
                unnamed.add(line);
            }
'''),
('''            if (!ended()) {
                refusal = cycle;
            }
''','''            if (refusal == null) {
                refusal = cycle;
            }
'''),
('''            return byProperty.isEmpty() && !ended() ? Routed.NONE
                    : new Routed(new HashSet<>(byProperty.keySet()), gap, refusal, top,
''','''            return byProperty.isEmpty() && refusal == null ? Routed.NONE
                    : new Routed(new HashSet<>(byProperty.keySet()), !twoClasses.isEmpty(), refusal, top,
'''),
('''            if (ended()) {
                return new Routes(Map.of(), Map.of(), gap, refusal);
            }
''','''            if (refusal != null) {
                return new Routes(Map.of(), Map.of(), Map.of(), refusal);
            }
'''),
('''            return Routes.of(byProperty, without, targets, md, model);
''','''            return Routes.of(byProperty, without, targets, twoClasses, md, model);
'''),
])
