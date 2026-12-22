import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import lr_risk_ref as K
for cfg, key in [(("LOGLINEAR_DF", "FLAT_FWD"), (5, "USD_D", "2Y")), (("LINEAR_ZERO", "FLAT_FWD"), (5, "USD_D", "3M"))]:
    t, c, p = key
    print(cfg, key)
    for h1 in (1e-3, 1e-4, 1e-5, 1e-6, 1e-7):
        h2 = h1 / 2
        up1 = K.npvs_under({(c, p): h1}, *cfg)[t]; dn1 = K.npvs_under({(c, p): -h1}, *cfg)[t]
        up2 = K.npvs_under({(c, p): h2}, *cfg)[t]; dn2 = K.npvs_under({(c, p): -h2}, *cfg)[t]
        d1 = (up1 - dn1) / (2 * h1); d2 = (up2 - dn2) / (2 * h2)
        print("  h=%g central %r richardson %r" % (h1, d2, (4 * d2 - d1) / 3))
