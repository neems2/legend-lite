"""Story 9's days, by hand: what each evening brings, and the right numbers after each, in plain Python. Nothing here asks lite or a database."""
from kit import *
import collections
SYMBOLS, REGIONS = ('AAA', 'BBB', 'CCC'), ('EMEA', 'APAC', 'AMER')
HISTORY = [d for i in range(26) if (d := date(2026, 10, 26) + dt.timedelta(i)).weekday() < 5]                      # four weeks to Friday 20 November
MON23, TUE24, WED25, THU26, FRI27, MON30, TUE1, WED2 = LIVE = [date(2026, 11, d) for d in (23, 24, 25, 26, 27, 30)] + [date(2026, 12, d) for d in (1, 2)]
ALL = HISTORY + LIVE; COLS, PRICE = ['ID', 'DAY', 'REGION', 'SYMBOL', 'QTY', 'PX'], ['DAY', 'SYMBOL', 'CLOSE']
def close(day, s): return D(10 * (1 + SYMBOLS.index(s))) + D(ALL.index(day) * 7 % 13) * D('0.15') + D('0.0025')
def traded(day, region):
    """What one region's file holds that evening: four trades; New York is shut on the 26th."""
    n, r = ALL.index(day), REGIONS.index(region)
    return [] if (day, region) == (THU26, 'AMER') else [(10000 + n * 100 + r * 10 + k, day, region, SYMBOLS[(n + r + k) % 3], (n * 31 + r * 17 + k * 23) % 40 - 8, close(day, SYMBOLS[(n + r + k) % 3]) - D('0.0500')) for k in range(4)]
def priced(day): return [(day, s, close(day, s)) for s in SYMBOLS]
class Known:
    """What has truly been sent by now, wherever lite may be: its picture is what the desk's product should say."""
    def __init__(self): self.trades, self.prices = {}, {}
    def take(self, trades=(), prices=()): self.trades.update({t[0]: t for t in trades}); self.prices.update({p[:2]: p[2] for p in prices})
    def last(self): return {s: self.prices[max(d for d, x in self.prices if x == s), s] for s in SYMBOLS}
    def picture(self):
        q = collections.Counter()
        for _, _, r, s, n, _ in self.trades.values(): q[r, s] += n
        c = self.last(); return [(r, s, n, c[s], n * c[s]) for (r, s), n in sorted(q.items())]
LIMITS = {(r, s): D(1000 * (1 + (i * 5 + j * 3) % 7)) for i, r in enumerate(REGIONS) for j, s in enumerate(SYMBOLS)}
def breaches(picture): return [(r, s, v, LIMITS[r, s]) for r, s, _, _, v in picture if v > LIMITS[r, s]]
if __name__ == '__main__':
    k = Known()
    for d in ALL:
        for r in REGIONS: k.take(traded(d, r))
        k.take(prices=priced(d))
        if d >= HISTORY[-1]: print(d, [(r, s, str(v)) for r, s, _, _, v in k.picture()], '\n   over:', [(r, s, str(v), int(m)) for r, s, v, m in breaches(k.picture())])
