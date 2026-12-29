"""Teams that use each other's data (teams.py) on a Postgres server, each team an account of its own."""

import functools
import unittest

import psycopg
import teams
from postgres_server import USER, postgres

PORT = 0
TEAMS = ("desk", "risk", "fin")


def setUpModule():
    global PORT
    PORT = unittest.enterModuleContext(postgres())
    with psycopg.connect(host="127.0.0.1", port=PORT, user=USER, dbname="postgres", autocommit=True) as admin:
        for team in TEAMS:
            admin.execute(f"CREATE ROLE {team} LOGIN")


class OnPostgres(teams.Teams):
    databases = 0

    def setUp(self):
        super().setUp()
        OnPostgres.databases += 1
        self.database = f"shared{OnPostgres.databases}"
        with psycopg.connect(host="127.0.0.1", port=PORT, user=USER, dbname="postgres", autocommit=True) as admin:
            admin.execute(f"CREATE DATABASE {self.database}")
        with self.opens(USER, autocommit=True) as admin:
            for team in TEAMS:
                admin.execute(f"GRANT CREATE ON DATABASE {self.database} TO {team}")
                admin.execute(f"ALTER DEFAULT PRIVILEGES FOR ROLE {team} REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC")

    def connection(self):
        at = f"name: '{self.database}'; host: '127.0.0.1'; port: {PORT};"
        return f"type: Postgres; specification: Static {{ {at} }}; auth: Test;"

    def opens(self, user, **more):
        return psycopg.connect(host="127.0.0.1", port=PORT, user=user, dbname=self.database, **more)

    def session(self, team):
        return {"opens": functools.partial(self.opens, team)}

    def give(self, team, product, views, functions, to):
        schema = product.replace("::", "__")
        with self.opens(team) as c:
            c.execute(f"GRANT USAGE ON SCHEMA {schema} TO {to}")
            for view in views:
                c.execute(f"GRANT SELECT ON {schema}.{view} TO {to}")
            for function in functions:
                c.execute(f"GRANT EXECUTE ON FUNCTION {schema}.{function}(VARCHAR) TO {to}")
