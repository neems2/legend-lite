"""Teams that use each other's data (teams.py) through lite's server on Postgres, each team a person whom a Kerberos server
knows: the server plans every command and query and runs it in the database as whoever asks. Started by
KerberosTeamsPostgresTest (//python:teams_server_kerberos_test), with each person's tickets beside the others'."""

import base64
import os

import gssapi
import psycopg
import teams
from psycopg.sql import SQL, Identifier

import legend_lite as ll

PORT = int(os.environ["LITE_POSTGRES_PORT"])
# the people that the login server knows, a team each
PEOPLE = {"desk": "alice", "risk": "bob", "fin": "carol"}


def lite(team):
    """Lite's server as ``team`` asks it, by its own tickets, which the server hands on to the database."""

    def ticket():
        context = gssapi.SecurityContext(
            name=gssapi.Name("HTTP@localhost", gssapi.NameType.hostbased_service),
            creds=gssapi.Credentials(
                usage="initiate", store={"ccache": os.environ[f"TICKETS_OF_{PEOPLE[team].upper()}"]}
            ),
            mech=gssapi.OID.from_int_seq("1.3.6.1.5.5.2"),
            flags=gssapi.RequirementFlag.mutual_authentication | gssapi.RequirementFlag.delegate_to_peer,
        )
        return "Negotiate " + base64.b64encode(context.step()).decode()

    return ll.LiteServer(os.environ["LITE_ADDRESS"], signs_in=ticket)


class ThroughTheServer(teams.Teams):
    databases = 0
    longest = 63

    def setUp(self):
        super().setUp()
        ThroughTheServer.databases += 1
        self.database = f"shared{ThroughTheServer.databases}"
        with self.admin("postgres") as admin:
            admin.execute(SQL("CREATE DATABASE {}").format(Identifier(self.database)))
        with self.admin() as admin:
            for person in PEOPLE.values():
                its = Identifier(person)
                admin.execute(SQL("GRANT CREATE ON DATABASE {} TO {}").format(Identifier(self.database), its))
                revoked = SQL("ALTER DEFAULT PRIVILEGES FOR ROLE {} REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC")
                admin.execute(revoked.format(its))

    def admin(self, database=None):
        return psycopg.connect(
            host="127.0.0.1", port=PORT, user="postgres", dbname=database or self.database, autocommit=True
        )

    def connection(self):
        at = f"name: '{self.database}'; host: 'localhost'; port: {PORT};"
        return f"type: Postgres; specification: Static {{ {at} }}; auth: DelegatedKerberos;"

    def session(self, team):
        return {"server": lite(team)}

    def acts(self, team):
        """A session whose rights are ``team``'s: the administrator's own, which takes its role."""
        session = self.admin()
        session.execute(SQL("SET ROLE {}").format(Identifier(PEOPLE[team])))
        return session

    def sql(self, team, statement):
        with self.acts(team) as c:
            said = c.execute(statement)
            return said.fetchall() if said.description else []

    def give(self, team, product, views, functions, to):
        schema, reader = product.replace("::", "__").lower(), Identifier(PEOPLE[to])
        with self.acts(team) as c:
            c.execute(SQL("GRANT USAGE ON SCHEMA {} TO {}").format(Identifier(schema), reader))
            for view in views:
                c.execute(SQL("GRANT SELECT ON {} TO {}").format(Identifier(schema, view), reader))
            for function in functions:
                call = SQL("GRANT EXECUTE ON FUNCTION {}(VARCHAR) TO {}")
                c.execute(call.format(Identifier(schema, function), reader))
