"""Teams that use each other's data (teams.py) on one DuckDB file, which has no accounts."""

import teams


class OnAFile(teams.Teams):
    accounts = False

    def connection(self):
        file = (self.folder / "shared.duckdb").as_posix()
        return f"type: DuckDB; specification: DuckDB {{ path: '{file}'; }}; auth: Test;"

    def session(self, team):
        return {}

    def give(self, team, product, views, functions, to):
        pass

    def give_past(self, team, product, function, to):
        pass
