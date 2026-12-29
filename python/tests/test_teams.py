"""Teams that use each other's data (teams.py) on one DuckDB file, which has no accounts."""

import duckdb
import teams


class OnAFile(teams.Teams):
    accounts = False

    def connection(self):
        file = (self.folder / "shared.duckdb").as_posix()
        return f"type: DuckDB; specification: DuckDB {{ path: '{file}'; }}; auth: Test;"

    def session(self, team):
        return {}

    def sql(self, team, statement):
        with duckdb.connect(self.folder / "shared.duckdb") as c:
            return c.execute(statement).fetchall()

    def give(self, team, product, views, functions, to):
        pass
