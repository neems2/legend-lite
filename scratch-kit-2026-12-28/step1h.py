def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('ResolvedPure.java',[
('''    /** An explosion, a gap of lite's. */
    record Explosion(ClassMapping.Pure.PropertyBinding written) implements Line {
    }
''','''    /** An explosion, a gap of lite's. {@code key}: the property it is kept under. */
    record Explosion(ClassMapping.Pure.PropertyBinding written, String key) implements Line {
    }
'''),
('''        List<Line> lines = new ArrayList<>(pcm.propertyBindings().size());
        Set<String> mapped = new HashSet<>();
        List<String> again = new ArrayList<>(0);
''','''        List<Line> lines = new ArrayList<>(pcm.propertyBindings().size());
        Set<String> mapped = new HashSet<>();
        List<String> again = new ArrayList<>(0);
        Set<String> gaps = new HashSet<>(0);
'''),
('''                boolean collides = model.knowledge().propertyType(tgt, pb.propertyName()) != null;
                lines.add(new Local(pb, collides));
                if (collides) {
                    return new ResolvedPure(tgt, lines, again, List.of());
                }
                if (!mapped.add(pb.propertyName())) {
                    again.add(pb.propertyName());
                }
                continue;
            }
            if (pb.explode()) {
                lines.add(new Explosion(pb));
                return new ResolvedPure(tgt, lines, again, List.of());
            }
''','''                boolean collides = model.knowledge().propertyType(tgt, pb.propertyName()) != null;
                lines.add(new Local(pb, collides));
                if (collides) {
                    gaps.add(pb.propertyName());
                }
                if (!mapped.add(pb.propertyName()) && !collides) {
                    again.add(pb.propertyName());
                }
                continue;
            }
'''),
('''            if (!mapped.add(key)) {
                again.add(key);
            }
''','''            if (pb.explode()) {
                gaps.add(key);
            }
            if (!mapped.add(key) && !gaps.contains(key)) {
                again.add(key);
            }
            if (pb.explode()) {
                lines.add(new Explosion(pb, key));
                continue;
            }
'''),
])
sub('M2mRouteGuards.java',[
('''    /** Mapping-LOCAL property field (+prodId: String[1]: expr — engine
     * local-property semantics; the XStore assoc-key idiom): typed by its
     * own value as a local binding, composed as an extra
     * binding column. A local COLLIDING with a declared property stays
     * the designed poison (audit 21a: the name-keyed binding table
     * cannot hold both, and silent retargeting was the original bug). */
    static com.legend.model.SetNode.Bound localField(
            com.legend.model.ClassMapping.Pure.PropertyBinding pb,
            com.legend.model.@com.legend.base.Nullable ClassDefinition tgt,
            ResolvedMapping md, boolean collides) {
        if (tgt != null && collides) {
            // a gap of lite's, refused when a query needs the class (legend-engine 4.145.0 compiles such a model:
            // the normalizer on demand, 2026-12-16)
            throw new com.legend.error.NotImplementedException(
                    "M2M local mapping property '+" + pb.propertyName()
                  + "' collides with a declared property of '"
                  + tgt.qualifiedName() + "' — locals are distinct (engine)"
                  + " and the shared binding table cannot hold both;"
                  + " mapping=" + md.qualifiedName());
        }
''','''    /** Mapping-LOCAL property field (+prodId: String[1]: expr — engine
     * local-property semantics; the XStore assoc-key idiom): typed by its
     * own value as a local binding, composed as an extra
     * binding column. One of a declared property's name is a gap of lite's: the binding table is keyed by name and
     * cannot hold both, so the name is refused, whichever of the two is read. */
    static com.legend.model.SetNode.Bound localField(
            com.legend.model.ClassMapping.Pure.PropertyBinding pb,
            com.legend.model.@com.legend.base.Nullable ClassDefinition tgt,
            ResolvedMapping md, boolean collides) {
        if (tgt != null && collides) {
            return new com.legend.model.SetNode.Bound(pb.propertyName(), new com.legend.model.SetNode.Unsupported(
                    new com.legend.error.NotImplementedException(
                    "M2M local mapping property '+" + pb.propertyName()
                  + "' collides with a declared property of '"
                  + tgt.qualifiedName() + "' — locals are distinct (engine)"
                  + " and the shared binding table cannot hold both;"
                  + " mapping=" + md.qualifiedName())), false);
        }
'''),
])
sub('MappingNormalizer.java',[
('''                case ResolvedPure.Explosion explosion -> throw new NotImplementedException(
                        CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, "M2M explosion '" + pb.propertyName() + "*' is a"
                      + " roadmap feature (index-aligned zip fan-out \\u2014 one"
                      + " target instance per source element); mapping="
                      + md.qualifiedName());
                case ResolvedPure.Value value -> fields.put(value.key(), new SetNode.Bound(value.key(),
                        value.decode() == null ? m2mPropertyValue(pb, value.valueClass(), md)
                                : m2mEnumeration(pb, pcm.className(), value.decode()), false));
            }
''','''                case ResolvedPure.Explosion explosion -> fields.put(explosion.key(), new SetNode.Bound(
                        explosion.key(), new SetNode.Unsupported(new NotImplementedException(
                        CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, "M2M explosion '" + pb.propertyName() + "*' is a"
                      + " roadmap feature (index-aligned zip fan-out \\u2014 one"
                      + " target instance per source element); mapping="
                      + md.qualifiedName())), false));
                // a name an earlier line made a gap stays one
                case ResolvedPure.Value value -> fields.merge(value.key(), new SetNode.Bound(value.key(),
                        value.decode() == null ? m2mPropertyValue(pb, value.valueClass(), md)
                                : m2mEnumeration(pb, pcm.className(), value.decode()), false),
                        (held, next) -> held.value() instanceof SetNode.Unsupported ? held : next);
            }
'''),
('''            throw new NotImplementedException(CatalogFeature.M2M_ENUMERATION, "property '" + pb.propertyName() + "' of '"
                    + ownerClassFqn + "' is given through enumeration mapping '" + pb.enumMappingId() + "', which lists no value");
''','''            return new SetNode.Unsupported(new NotImplementedException(CatalogFeature.M2M_ENUMERATION, "property '"
                    + pb.propertyName() + "' of '" + ownerClassFqn + "' is given through enumeration mapping '"
                    + pb.enumMappingId() + "', which lists no value"));
'''),
('''                case ResolvedRelation.Returning returning -> throw new NotImplementedException(
                        "Relation set's Inline '" + c.property() + "' returns to set '" + c.inlineSetId()
                        + "', which is being spliced; mapping=" + md.qualifiedName());
''','''                case ResolvedRelation.Returning returning -> fields.put(c.property(), new DeclaredField(
                        new SetNode.Unsupported(new NotImplementedException("Relation set's Inline '" + c.property()
                                + "' returns to set '" + c.inlineSetId() + "', which is being spliced; mapping="
                                + md.qualifiedName())), Found.is(null)));
'''),
])
