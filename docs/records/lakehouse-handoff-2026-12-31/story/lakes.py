"""The three databases story 9 is played on, each behind the same few calls: whose session, the connection's text, what an administrator gives, what has no meaning there."""
from kit import *
import contextlib, uuid
class Lake:
    parquet = accounts = True; p = ''; why = {}
    def login(self, who): return who
    def ddl(self, text): self.sql('admin', text)
    def ask(self, who, model, query, at, params=None): return rows(ll.run_query(model, query, at, params, opens=self.opens(who)))
    def tables(self, who, schema): return sorted({r[0].lower() for r in self.sql(who, f"SELECT table_name FROM information_schema.tables WHERE lower(table_schema) = '{schema}'")})
    def columns(self, who, schema): return [(a.lower(), b.lower()) for a, b in self.sql(who, f"SELECT table_name, column_name FROM information_schema.columns WHERE lower(table_schema) = '{schema}' ORDER BY table_name, ordinal_position")]
    def call(self, f, *args): return f"{f}({', '.join(args)})"
class Postgres(Lake):
    name, parquet, db = 'Postgres', False, 'lake_week'
    why = {'parquet': 'Postgres reads no Parquet file, and lite says so: the prices come as CSV here'}
    def fresh(self):
        fresh(self.db)
        for d in ('desk_deploy', 'risk_deploy'): admin(f'GRANT CREATE ON DATABASE {self.db} TO {d}; ALTER DEFAULT PRIVILEGES FOR ROLE {d} REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC', self.db)
    def opens(self, who): return on('postgres' if who == 'admin' else who, self.db)
    def sql(self, who, text): return sql('postgres' if who == 'admin' else who, text, db=self.db)
    def connection(self, name, store): return f"RelationalDatabaseConnection {name}\n{{ store: {store}; type: Postgres; specification: Static {{ name: '{self.db}'; host: '127.0.0.1'; port: {PORT}; }}; auth: Test; }}\n"
    def loads(self, schema, who): self.ddl(f'GRANT USAGE ON SCHEMA {schema} TO {who}; GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA {schema} TO {who}')
    def reads(self, schema, *who): self.ddl('; '.join(f'GRANT USAGE ON SCHEMA {schema} TO {w}; GRANT SELECT ON ALL TABLES IN SCHEMA {schema} TO {w}; GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA {schema} TO {w}' for w in who))
    def drop(self): admin(f'DROP DATABASE IF EXISTS {self.db} WITH (FORCE)', 'postgres'); [admin(f'DROP ROLE IF EXISTS {a}', 'postgres') for a in ACCOUNTS]
class DuckDB(Lake):
    name, accounts, file = 'DuckDB', False, FILES / 'week.duckdb'
    why = {'accounts': 'a DuckDB file has no accounts: whoever opens it may do everything'}
    def fresh(self): self.drop()
    def opens(self, who): return None  # lite opens the file that the model names
    def sql(self, who, text):
        import duckdb
        with contextlib.closing(duckdb.connect(str(self.file))) as c: got = c.execute(text); return [tuple(r) for r in got.fetchall()] if got.description else []
    def connection(self, name, store): return f"RelationalDatabaseConnection {name}\n{{ store: {store}; type: DuckDB; specification: DuckDB {{ path: '{self.file}'; }}; auth: Test; }}\n"
    def loads(self, *a): pass
    def reads(self, *a): pass
    def drop(self): [f.unlink() for f in FILES.glob('week.duckdb*')]
class Snowflake(Lake):
    """One user, by the properties file that tools/cloud-lane-credentials.sh writes. Whoever deploys and whoever loads is the role that the file names; the people who read are a second role of the same user's, which is given what each needs, and no more."""
    name, p = 'Snowflake', 'lite_week_'
    why = {'loaders': 'one user here: whoever deploys and loads is the owner, so their rights prove nothing', 'limited': 'the people who read share one role here, and it holds RISK\'s own rights'}
    def __init__(self):
        file = pathlib.Path(os.environ.get('LEGENDLITE_PCT_CLOUD_PROPERTIES', pathlib.Path.home() / '.legendlite/cloud-pct.properties'))
        self.said = {n.strip(): re.sub(r'\\(.)', r'\1', v.strip()) for n, _, v in (l.partition('=') for l in file.read_text().split('\n') if '=' in l and not l.startswith('#'))}
        self.account, self.region, self.cloud, self.role = re.search(r'//([^.]+)\.([^.]+)\.([^.]+)\.snowflakecomputing\.com/.*[?&]role=([^&]+)', self.said['snowflake.url']).groups()
        os.environ.update(LAKE_KEY=pathlib.Path(self.said['snowflake.property.private_key_file']).read_text(), LAKE_PASS=self.said['snowflake.property.private_key_file_pwd'])
        self.limited, self.house = self.second()
        HIDE.extend(sorted({self.account, self.limited, self.house, self.role, *(self.said[f'snowflake.{k}'] for k in ('database', 'warehouse', 'property.user', 'property.private_key_file'))}, key=len, reverse=True))
    def connect(self):
        import snowflake.connector as sc; s = self.said
        return sc.connect(account=f'{self.account}.{self.region}.{self.cloud}', user=s['snowflake.property.user'], authenticator='SNOWFLAKE_JWT', private_key_file=s['snowflake.property.private_key_file'], private_key_file_pwd=s['snowflake.property.private_key_file_pwd'], database=s['snowflake.database'], warehouse=s['snowflake.warehouse'], role=self.role, session_parameters={'TIMEZONE': 'UTC'})
    def second(self):
        """Another role of the user's that may use the database and has a warehouse, found as python/tests/test_teams_snowflake_live.py finds it."""
        for role in json.loads(self.sql('admin', 'SELECT CURRENT_AVAILABLE_ROLES()')[0][0]):
            if role in (self.role, 'PUBLIC'): continue
            may = {(on, its) for _, what, on, its, *_ in self.sql('admin', f'SHOW GRANTS TO ROLE "{role}"') if what == 'USAGE'}; houses = sorted(its for on, its in may if on == 'WAREHOUSE')
            if houses and ('DATABASE', self.said['snowflake.database']) in may: return role, houses[0]
        raise SystemExit('the user has no second role that may use the database and a warehouse')
    def login(self, who): return self.said['snowflake.property.user']
    def fresh(self): self.drop()
    def drop(self):
        for (s,) in self.sql('admin', f"SELECT schema_name FROM information_schema.schemata WHERE startswith(schema_name, '{self.p.upper()}')"): self.ddl(f'DROP SCHEMA IF EXISTS "{s}"')
    def opens(self, who):
        if who in ('admin', 'desk_deploy', 'desk_load', 'desk_ann', 'risk_deploy', 'risk_load'): return self.connect
        def limited():
            c = self.connect(); cur = c.cursor()
            for s in (f'USE ROLE "{self.limited}"', 'USE SECONDARY ROLES NONE', f'USE WAREHOUSE "{self.house}"'): cur.execute(s)
            return c
        return limited
    def sql(self, who, text):
        with contextlib.closing(self.opens(who)()) as c: got = c.cursor().execute(text); return [tuple(r) for r in got.fetchall()]
    def connection(self, name, store):
        s = self.said; return (f"RelationalDatabaseConnection {name}\n{{ store: {store}; type: Snowflake; specification: Snowflake {{ name: '{s['snowflake.database']}'; account: '{self.account}'; warehouse: '{s['snowflake.warehouse']}'; region: '{self.region}'; cloudType: '{self.cloud}'; role: '{self.role}'; }};\n"
            f"  auth: SnowflakePublic {{ publicUserName: '{s['snowflake.property.user']}'; privateKeyVaultReference: 'LAKE_KEY'; passPhraseVaultReference: 'LAKE_PASS'; }}; }}\n")
    def loads(self, *a): pass
    def reads(self, schema, *who):
        with contextlib.closing(self.opens('admin')()) as c:
            for s in (f'GRANT USAGE ON SCHEMA {schema} TO ROLE "{self.limited}"', *(f'GRANT SELECT ON ALL {k} IN SCHEMA {schema} TO ROLE "{self.limited}"' for k in ('TABLES', 'VIEWS')), f'GRANT USAGE ON ALL FUNCTIONS IN SCHEMA {schema} TO ROLE "{self.limited}"'): c.cursor().execute(s)
    def call(self, f, *args): return f"TABLE({f}({', '.join(args)}))"
LAKES = {'postgres': Postgres, 'duckdb': DuckDB, 'snowflake': Snowflake}
