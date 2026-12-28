p='/tmp/claude-0/s/042001204567/scratchpad/s6/bodyviews.md'
s=open(p).read()
def one(a,b):
    global s
    assert s.count(a)==1,(s.count(a),a[:80]); s=s.replace(a,b)
one("""is a gap of lite's: legend-engine answers it, `main` refused it with a type error or answered one row's value.
""","""is a gap of lite's: legend-engine answers it, and `main` refused it too, with a type error.
""")
one("""- The timing on both hosts comes with the review.
""","""- Timed by itself against `main`, level in all eight cases (runs differ by about 2%):

| Case | `main` to this, ms | Change |
|---|---|---|
| Projects, engine (JSON), browser | 280 to 283, then 275 to 276 | +1.0% ± 0.6 in 4 launches, +0.3% ± 0.4 in 8 |
| Trading, engine (JSON), browser | 287 to 287 | 0.0% ± 1.2 |
| Projects, lite (text), browser | 520 to 519 | 0.0% ± 1.8 |
| Trading, lite (text), browser | 530 to 524 | -1.2% ± 1.2 |
| Projects, engine (JSON), JVM | 107 to 107 | -2%, the middle of 11 rounds |
| Trading, engine (JSON), JVM | 110 to 110 | -1%, of 11 |
| Projects, lite (text), JVM | 188 to 186 | +1%, of 17 |
| Trading, lite (text), JVM | 197 to 196 | +1%, of 17 |
""")
open(p,'w').write(s)
