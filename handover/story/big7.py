from desk import *
H, P = "ID,DAY,BOOK,SKU,QTY\n", "SKU,PX\n"; day = "2026-11-02"; N = 2_000_000
p = file("prices.csv", P + "".join(f"S{i},1.5\n" for i in range(400)))
one = file("one.csv", H + "".join(f"t{i},{day},b{i%30},S{i%400},{i}\n" for i in range(N)))
M = model().replace("autoTrigger=true", "")
ll.deploy(M, "desk::D", opens=opens)
try:
    for i in range(3):
        said, took = load(M, day, {"TRADE": one, "PRICE": p}, request=f"r{i}"); print(took, str(said)[-70:], flush=True)
finally: drop()
