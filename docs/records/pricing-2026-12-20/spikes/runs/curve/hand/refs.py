import os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import variants
for n, s in variants.PARTS:
    refs = sorted(set(re.findall(r"__let\d+", s)) - {n})
    print(n, len(s), refs)
print("FINAL refs", sorted(set(re.findall(r"__let\d+", variants.FINAL))))
print(dict(variants.PARTS)["__let12"][:700])
