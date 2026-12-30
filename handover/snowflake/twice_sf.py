"""Two refreshes of one view at the same moment, on Snowflake: a play, not a committed test."""
import concurrent.futures, unittest, collections
import test_teams_snowflake_live as m
class T(m.OnAnAccount):
    def runTest(self):
        self.shared()
        self.refresh()
        said = collections.Counter()
        price = 400
        for i in range(6):
            price += 1
            self.load("desk", "Prices", "PRICE", m.teams.PRICES.replace("400", str(price)))
            with concurrent.futures.ThreadPoolExecutor(3) as p:
                each = [p.submit(self.refresh) for _ in range(3)]
            for e in each:
                try: said["already" if e.result()["WORTH"][0] else "landed"] += 1
                except Exception as x: said[type(x).__name__ + ": " + str(x)[:300]] += 1
            table = f"{self.schemas['r']}.WORTH"
            open_ = self.sql("risk", f"SELECT SYMBOL, COUNT(*), MAX(VALUE) FROM {table} WHERE LAKE_OUT_ID = 999999999 GROUP BY 1 ORDER BY 1")
            batches = self.sql("risk", f"SELECT COUNT(*), COUNT(DISTINCT LAKE_IN_ID) FROM {table} WHERE SYMBOL = 'MSFT'")
            print(i, price * 50, open_, "MSFT versions", batches, "held", self.held()["MSFT"], flush=True)
        print(dict(said))
if __name__ == "__main__":
    unittest.TextTestRunner().run(unittest.TestSuite([T()]))
