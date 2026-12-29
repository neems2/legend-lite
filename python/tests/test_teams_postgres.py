"""Teams that use each other's data (teams.py) on a Postgres server, each team an account of its own."""

import functools
import unittest

import psycopg
import teams
from postgres_server import USER, postgres
from psycopg.sql import SQL, Identifier

PORT = 0
TEAMS = ("desk", "risk", "fin")


def setUpModule():
    global PORT
    PORT = unittest.enterModuleContext(postgres())
    with psycopg.connect(host="127.0.0.1", port=PORT, user=USER, dbname="postgres", autocommit=True) as admin:
        for team in TEAMS:
            admin.execute(SQL("CREATE ROLE {} LOGIN").format(Identifier(team)))


class OnPostgres(teams.Teams):
    databases = 0

    def setUp(self):
        super().setUp()
        OnPostgres.databases += 1
        self.database = f"shared{OnPostgres.databases}"
        with psycopg.connect(host="127.0.0.1", port=PORT, user=USER, dbname="postgres", autocommit=True) as admin:
            admin.execute(SQL("CREATE DATABASE {}").format(Identifier(self.database)))
        with self.opens(USER, autocommit=True) as admin:
            for team in TEAMS:
                its = Identifier(team)
                admin.execute(SQL("GRANT CREATE ON DATABASE {} TO {}").format(Identifier(self.database), its))
                revoked = SQL("ALTER DEFAULT PRIVILEGES FOR ROLE {} REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC")
                admin.execute(revoked.format(its))

    def connection(self):
        at = f"name: '{self.database}'; host: '127.0.0.1'; port: {PORT};"
        return f"type: Postgres; specification: Static {{ {at} }}; auth: Test;"

    def opens(self, user, **more):
        return psycopg.connect(host="127.0.0.1", port=PORT, user=user, dbname=self.database, **more)

    def session(self, team):
        return {"opens": functools.partial(self.opens, team)}

    def sql(self, team, statement):
        with self.opens(team) as c:
            return c.execute(statement).fetchall()

    def give(self, team, product, views, functions, to):
        schema, reader = product.replace("::", "__").lower(), Identifier(to)
        with self.opens(team) as c:
            c.execute(SQL("GRANT USAGE ON SCHEMA {} TO {}").format(Identifier(schema), reader))
            for view in views:
                c.execute(SQL("GRANT SELECT ON {} TO {}").format(Identifier(schema, view), reader))
            for function in functions:
                call = SQL("GRANT EXECUTE ON FUNCTION {}(VARCHAR) TO {}")
                c.execute(call.format(Identifier(schema, function), reader))

    def give_past(self, team, product, function, to):
        call = SQL("GRANT EXECUTE ON FUNCTION {}(TIMESTAMP) TO {}")
        with self.opens(team) as c:
            c.execute(call.format(Identifier(product.replace("::", "__").lower(), function), Identifier(to)))
