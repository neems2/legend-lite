import math, sys
sys.path.insert(0, ".")
import QuantLib as ql
import curve_ref as C
R = C.R
qs = C.base_quotes()
R.FRAS, R.DEPOSITS = C.cal_fras(qs), []
for interp in ("LINEAR_ZERO", "LOGLINEAR_DF"):
    ref = C.build(qs, interp)
    got, _ = C.proto(qs, interp, [])
    for label, ks in (("QuantLib", ref), ("prototype", {c: [(l, d, z) for (l, d, _), z in zip(ref[c], got[c])] for c in ref})):
        R.KNOTS["EUR_D"], R.KNOTS["EUR_3M"] = ks["EUR_D"], ks["EUR_3M"]
        v = R.npvs(interp, "FLAT_FWD", C.cal_legs(qs), True)
        print(interp, label, "max |PV| of the 23 instruments (notional 1e6): %.2e" % max(abs(x) for x in v.values()),
              "worst trade", max(v, key=lambda t: abs(v[t])))
