import re,subprocess
def edit(path, pairs):
    s=open(path,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(path,s.count(a),a[:80])
        s=s.replace(a,b)
    open(path,'w',encoding='utf-8').write(s)
N='core/src/main/java/com/legend/normalizer/'
edit(N+'MappingNormalizer.java',[("""                case ResolvedPure.Explosion explosion -> fields.put(explosion.key(), new SetNode.Bound(
                        explosion.key(), new SetNode.Unsupported(new NotImplementedException(
                        CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, "M2M explosion '" + pb.propertyName() + "*' is a"
                      + " roadmap feature (index-aligned zip fan-out \\u2014 one"
                      + " target instance per source element); mapping="
                      + md.qualifiedName())), false));
""","""                // it makes an instance of each of its values, so it says how many the set has
                case ResolvedPure.Explosion explosion -> throw new NotImplementedException(
                        CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, "M2M explosion '" + pb.propertyName() + "*' is a"
                      + " roadmap feature (index-aligned zip fan-out \\u2014 one"
                      + " target instance per source element); mapping="
                      + md.qualifiedName());
""")])
edit(N+'ResolvedPure.java',[("""    /** An explosion, a gap of lite's. {@code key}: the property it is kept under. */
    record Explosion(ClassMapping.Pure.PropertyBinding written, String key) implements Line {
""","""    /** An explosion, a gap of lite's. */
    record Explosion(ClassMapping.Pure.PropertyBinding written) implements Line {
"""),("""            if (pb.explode()) {
                gaps.add(key);
            }
            if (!mapped.add(key) && !gaps.contains(key)) {
                again.add(key);
            }
            if (pb.explode()) {
                lines.add(new Explosion(pb, key));
                continue;
            }
""","""            if (!mapped.add(key) && !gaps.contains(key)) {
                again.add(key);
            }
            if (pb.explode()) {
                lines.add(new Explosion(pb));
                continue;
            }
""")])
