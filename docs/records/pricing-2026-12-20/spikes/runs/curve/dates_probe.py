import QuantLib as ql
vd = ql.Date(21, 12, 2026); ql.Settings.instance().evaluationDate = vd
TGT = ql.TARGET()
def iso(d): return "%04d-%02d-%02d" % (d.year(), d.month(), d.dayOfMonth())
dh = ql.RelinkableYieldTermStructureHandle(); ph = ql.RelinkableYieldTermStructureHandle()
estr = ql.OvernightIndex("ESTR", 0, ql.EURCurrency(), TGT, ql.Actual360(), dh)
e3m = ql.IborIndex("E3M", ql.Period(3, ql.Months), 2, ql.EURCurrency(), TGT, ql.ModifiedFollowing, True, ql.Actual360(), ph)
for t in ["1W", "1M", "3M", "6M", "1Y", "2Y", "3Y", "5Y", "7Y", "10Y", "15Y", "20Y"]:
    h = ql.OISRateHelper(2, ql.Period(t), ql.QuoteHandle(ql.SimpleQuote(0.02)), estr)
    sw = h.swap()
    fl = [ql.as_coupon(c) for c in sw.fixedLeg()]
    print("OIS", t, iso(h.earliestDate()), iso(h.maturityDate()), iso(h.pillarDate()), iso(h.latestRelevantDate()),
          [(iso(c.accrualStartDate()), iso(c.accrualEndDate()), iso(c.date())) for c in fl][-2:], len(fl))
dep = ql.DepositRateHelper(ql.QuoteHandle(ql.SimpleQuote(0.02)), e3m)
print("DEP", iso(dep.earliestDate()), iso(dep.maturityDate()), iso(dep.pillarDate()))
for m in [3, 6, 9]:
    f = ql.FraRateHelper(ql.QuoteHandle(ql.SimpleQuote(0.02)), m, e3m)
    print("FRA", m, iso(f.earliestDate()), iso(f.maturityDate()), iso(f.pillarDate()))
for t in ["2Y", "3Y", "5Y", "7Y", "10Y", "15Y", "20Y"]:
    h = ql.SwapRateHelper(ql.QuoteHandle(ql.SimpleQuote(0.02)), ql.Period(t), TGT, ql.Annual, ql.ModifiedFollowing,
                          ql.Thirty360(ql.Thirty360.BondBasis), e3m, ql.QuoteHandle(), ql.Period(0, ql.Days), dh,
                          ql.nullInt(), ql.Pillar.LastRelevantDate, ql.Date(), False, True)
    sw = h.swap()
    fc = [ql.as_floating_rate_coupon(c) for c in sw.floatingLeg()]
    def row(c):
        v = e3m.valueDate(c.fixingDate()); m = e3m.maturityDate(v)
        return (iso(c.accrualStartDate()), iso(c.accrualEndDate()), iso(c.date()), iso(v), iso(m))
    print("SWP", t, iso(h.earliestDate()), iso(h.maturityDate()), iso(h.pillarDate()), len(fc), [row(c) for c in fc[:1]], [row(c) for c in fc[-1:]])
    odd = [row(c) for c in fc if row(c)[1] != row(c)[4] or row(c)[0] != row(c)[3]]
    print("    forward dates differing from accrual dates:", odd)
