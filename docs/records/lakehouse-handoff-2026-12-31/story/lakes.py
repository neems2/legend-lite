"""The three databases the desk's week is played on, each behind the same few calls: whose session, the connection's text, who gives which right, what cannot be done there.
Where a database has accounts, each has what lite's `rights` prints for it and nothing more. One right is given by hand: RISK's analyst may read RISK's own tables."""
from kit import *
import contextlib, uuid
class Lake:
    parquet = accounts = True; p = ''; why = {}
    def __init__(self): self.live, self.lists = {}, {}  # what stands of each deployment, and what lite prints for it
    def lines(self, model, at, *does):
        """The statements that lite prints for whoever does one of `does`."""
        if (model, at) not in self.lists: self.lists[model, at] = ll.rights(model, at)['accounts']
        its = [r['statement'] for a in self.lists[model, at] if a['account'].startswith(does) for r in a['rights']]; assert its, (at, does); return its
    def login(self, who): return who
    def session(self, who):
        """How lite is handed `who`'s session: here one that Python opens itself. A road through a server hands lite the server, as `who` signed in to it ({'server': ...})."""
        return {'opens': self.opens(who)}
    def ddl(self, text): self.sql('admin', text)
    def deploys(self, who, text, at): return ll.deploy(text, at, **self.session(who))
    def ask(self, who, model, query, at, params=None): return rows(ll.run_query(model, query, at, params, **self.session(who)))
    def tables(self, who, schema): return sorted({r[0].lower() for r in self.sql(who, f"SELECT table_name FROM information_schema.tables WHERE lower(table_schema) = '{schema}'")})
    def columns(self, who, schema): return [(a.lower(), b.lower()) for a, b in self.sql(who, f"SELECT table_name, column_name FROM information_schema.columns WHERE lower(table_schema) = '{schema}' ORDER BY table_name, ordinal_position")]
    def call(self, f, *args): return f"{f}({', '.join(args)})"
    def history(self, text): return text  # where a deployment's tables stand: as its database keeps them
class Postgres(Lake):
    name, parquet, db = 'Postgres', False, 'lake_week'
    why = {'parquet': 'Postgres reads no Parquet file, and lite says so: the prices come as CSV here'}
    def fresh(self):
        """An administrator's part: nothing is everybody's, neither signing in nor a function that a deploy makes."""
        fresh(self.db); admin(f'REVOKE ALL ON DATABASE {self.db} FROM PUBLIC', self.db); [admin(f'ALTER DEFAULT PRIVILEGES FOR ROLE {d} REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC', self.db) for d in ('desk_deploy', 'risk_deploy')]
    def given(self, by, who, statements):
        """`statements` run by `by`, each account of lite's list by its name here: the company's entitlements account gives every right but its own and the deploying accounts', which an administrator does."""
        with contextlib.closing(on(by, self.db)()) as c:
            for s in statements: c.execute(re.sub('<([^>]+)>', lambda m: 'security' if m[1].startswith('gives rights') else who, s))
            c.commit()
    def deploys(self, who, text, at): self.given('postgres', who, self.lines(text, at, 'gives rights', 'deploys ')); got = super().deploys(who, text, at); self.live[at] = text; return got
    def opens(self, who): return on('postgres' if who == 'admin' else who, self.db)
    def sql(self, who, text): return sql('postgres' if who == 'admin' else who, text, db=self.db)
    def connection(self, name, store): return f"RelationalDatabaseConnection {name}\n{{ store: {store}; type: Postgres; specification: Static {{ name: '{self.db}'; host: '127.0.0.1'; port: {PORT}; }}; auth: Test; }}\n"
    def loads(self, schema, who): at = f'{schema}::Live'; self.given('security', who, self.lines(self.live[at], at, 'loads ', 'refreshes '))
    def reads(self, schema, *who):
        team, _, product = schema.partition('__'); at = f'{team}::Live'
        for w in who: self.given('security', w, self.lines(self.live[at], at, f'reads {team}::{product.capitalize()}') if product else [f'GRANT USAGE ON SCHEMA {schema} TO {w}', f'GRANT SELECT ON ALL TABLES IN SCHEMA {schema} TO {w}'])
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
class Iceberg(DuckDB):
    """DuckDB with its tables as Iceberg tables in a catalog: an Apache Polaris of this play's own, and a new, empty catalog in it. STORY_POLARIS names the program that starts one as lite's tests do (bazel-bin/testing/polaris: its first line is its address, and it stops where its input ends). Views and functions stand in the DuckDB file."""
    name, file, lake = 'DuckDB over Iceberg tables', FILES / 'week-iceberg.duckdb', FILES / 'week-iceberg-lake'
    ID, SECRET = 'root', 'localonly'
    def history(self, text): return re.sub(r'history: ((\w+)::\w+) keep', lambda m: f"history: {m[1]} as Iceberg(catalog={m[1]}Catalog, namespace='{m[2]}') keep", text)
    def fresh(self):
        import atexit, subprocess, urllib.parse, urllib.request
        self.drop(); self.lake.mkdir(parents=True); run = os.environ['STORY_POLARIS']; files = run + '.runfiles'; os.environ.update(LAKE_ID=self.ID, LAKE_SECRET=self.SECRET)
        server = subprocess.Popen([run], env={**os.environ, 'RUNFILES_DIR': files, 'JAVA_RUNFILES': files}, stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True); atexit.register(server.stdin.close)
        self.address = server.stdout.readline().strip(); assert self.address, 'Polaris did not start'
        direct = urllib.request.build_opener(urllib.request.ProxyHandler({}))  # never through a machine's own proxy
        def sent(method, path, body, token=None):
            asked = urllib.request.Request(self.address + path, data=body.encode(), method=method, headers={'Content-Type': 'application/json' if token else 'application/x-www-form-urlencoded', **({'Authorization': f'Bearer {token}'} if token else {})})
            with direct.open(asked) as got: return json.loads(got.read() or '{}')
        token = sent('POST', '/catalog/v1/oauth/tokens', urllib.parse.urlencode({'grant_type': 'client_credentials', 'client_id': self.ID, 'client_secret': self.SECRET, 'scope': 'PRINCIPAL_ROLE:ALL'}))['access_token']
        self.warehouse = f'w{uuid.uuid4().hex[:8]}'; root = self.lake.resolve().as_uri()
        sent('POST', '/management/v1/catalogs', json.dumps({'catalog': {'name': self.warehouse, 'type': 'INTERNAL', 'properties': {'default-base-location': root}, 'storageConfigInfo': {'storageType': 'FILE', 'allowedLocations': [root]}}}), token)
        sent('PUT', f'/management/v1/catalogs/{self.warehouse}/catalog-roles/catalog_admin/grants', json.dumps({'grant': {'type': 'catalog', 'privilege': 'CATALOG_MANAGE_CONTENT'}}), token)
    def connection(self, name, store):
        return super().connection(name, store) + f"RelationalDatabaseConnection {name}Catalog\n{{ store: {store}; type: Iceberg; specification: Iceberg {{ uri: '{self.address}/catalog'; warehouse: '{self.warehouse}'; }}; auth: UserNamePassword {{ userNameVaultReference: 'LAKE_ID'; passwordVaultReference: 'LAKE_SECRET'; }}; }}\n"
    def deploys(self, who, text, at): self.live[at] = text; return super().deploys(who, text, at)
    def sql(self, who, text):
        """By a connection of the caller's own, signed in to the catalog as a plan of lite's signs in."""
        import duckdb; from legend_lite import _runs, compiler
        if not getattr(self, 'signs', None):
            at, model = next(iter(self.live.items())); plan, _ = compiler.command_plan(model, at, {'deploy': {}}); (catalog,) = _runs.command_connection(plan)['catalogs']; self.signs = (catalog['signsIn'][0]['statement'], catalog['attach'])
        with contextlib.closing(duckdb.connect(str(self.file), config={'extension_directory': str(pathlib.Path(ll.__file__).parent / '_duckdb')})) as c:
            c.execute(self.signs[0], [self.ID, self.SECRET]); c.execute(self.signs[1]); got = c.execute(text); return [tuple(r) for r in got.fetchall()] if got.description else []
    def drop(self):
        import shutil
        [f.unlink() for f in FILES.glob('week-iceberg.duckdb*')]; shutil.rmtree(self.lake, ignore_errors=True)
class Snowflake(Lake):
    """One user, by the properties file that tools/cloud-lane-credentials.sh writes. Each account of the story is a role made inside the database. Nobody signs in as such a role, so the user's second role wears one at a time and has nothing else of the story's.
    The role that the file names is whoever gives rights: it makes the schemas and gives each account what lite's `rights` prints for it. What the second role makes as a deploying account is that account's from the end of the deploy."""
    name, p = 'Snowflake', 'lite_week_'
    PEOPLE = ('desk_deploy', 'desk_load', 'desk_ann', 'risk_deploy', 'risk_load', 'risk_bob', 'fin_cat')
    def __init__(self):
        file = pathlib.Path(os.environ.get('LEGENDLITE_PCT_CLOUD_PROPERTIES', pathlib.Path.home() / '.legendlite/cloud-pct.properties'))
        self.said = {n.strip(): re.sub(r'\\(.)', r'\1', v.strip()) for n, _, v in (l.partition('=') for l in file.read_text().split('\n') if '=' in l and not l.startswith('#'))}
        self.account, self.region, self.cloud, self.role = re.search(r'//([^.]+)\.([^.]+)\.([^.]+)\.snowflakecomputing\.com/.*[?&]role=([^&]+)', self.said['snowflake.url']).groups()
        os.environ.update(LAKE_KEY=pathlib.Path(self.said['snowflake.property.private_key_file']).read_text(), LAKE_PASS=self.said['snowflake.property.private_key_file_pwd'])
        super().__init__(); self.limited, self.house = self.second(); self.worn = None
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
    def its(self, who): return f'DATABASE ROLE "{self.said["snowflake.database"]}"."{self.p.upper()}{who.upper()}"'
    def give(self, *statements):
        with contextlib.closing(self.connect()) as c:
            for s in statements: c.cursor().execute(s)
    def fresh(self): self.drop(); self.give(*(f'CREATE {self.its(w)}' for w in self.PEOPLE), *(f'GRANT {self.its(w)} TO ROLE "{self.role}"' for w in self.PEOPLE if w.endswith('_deploy')))
    def drop(self):
        for (s,) in self.sql('admin', f"SELECT schema_name FROM information_schema.schemata WHERE startswith(schema_name, '{self.p.upper()}')"): self.ddl(f'DROP SCHEMA IF EXISTS "{s}"')
        self.give(*(f'DROP DATABASE ROLE IF EXISTS {self.its(w)[14:]}' for w in self.PEOPLE)); self.worn = None
    def wear(self, who):
        if self.worn != who: self.give(*([f'REVOKE {self.its(self.worn)} FROM ROLE "{self.limited}"'] if self.worn else []), f'GRANT {self.its(who)} TO ROLE "{self.limited}"'); self.worn = who
    def opens(self, who):
        if who == 'admin': return self.connect
        def limited():
            self.wear(who); c = self.connect(); cur = c.cursor()
            for s in (f'USE ROLE "{self.limited}"', 'USE SECONDARY ROLES NONE', f'USE WAREHOUSE "{self.house}"'): cur.execute(s)
            return c
        return limited
    def sql(self, who, text):
        with contextlib.closing(self.opens(who)()) as c: got = c.cursor().execute(text); return [tuple(r) for r in got.fetchall()]
    def connection(self, name, store):
        s = self.said; return (f"RelationalDatabaseConnection {name}\n{{ store: {store}; type: Snowflake; specification: Snowflake {{ name: '{s['snowflake.database']}'; account: '{self.account}'; warehouse: '{s['snowflake.warehouse']}'; region: '{self.region}'; cloudType: '{self.cloud}'; role: '{self.role}'; }};\n"
            f"  auth: SnowflakePublic {{ publicUserName: '{s['snowflake.property.user']}'; privateKeyVaultReference: 'LAKE_KEY'; passPhraseVaultReference: 'LAKE_PASS'; }}; }}\n")
    def printed(self, model, at, who, *does):
        """What lite prints for whoever does one of `does`, given to `who`; the second role has the warehouse and the database already, which no role of a database's own can be given."""
        self.give(*(re.sub(r'TO ROLE <[^>]+>', lambda _: f'TO {self.its(who)}', s) for s in self.lines(model, at, *does) if not re.match('GRANT USAGE ON (WAREHOUSE|DATABASE) ', s)))
    def deploys(self, who, text, at):
        self.printed(text, at, who, 'deploys ')
        try: got = ll.deploy(text, at, **self.session(who)); self.live[at] = text; return got
        finally: self.give(*(f'GRANT OWNERSHIP ON ALL {k} IN SCHEMA "{s}" TO {self.its(who)} COPY CURRENT GRANTS' for (s,) in self.sql('admin', f"SELECT schema_name FROM information_schema.schemata WHERE startswith(schema_name, '{at.split('::')[0].upper()}')") for k in ('TABLES', 'VIEWS', 'FUNCTIONS')))
    def loads(self, schema, who): self.printed(self.live[f'{schema}::Live'], f'{schema}::Live', who, 'loads ', 'refreshes ')
    def reads(self, schema, *who):
        team, _, product = schema.partition('__'); at = f'{team}::Live'
        for w in who:
            if product: self.printed(self.live[at], at, w, f'reads {team}::{product.capitalize()}')
            else: self.give(f'GRANT USAGE ON SCHEMA {schema} TO {self.its(w)}', f'GRANT SELECT ON ALL TABLES IN SCHEMA {schema} TO {self.its(w)}')
    def call(self, f, *args): return f"TABLE({f}({', '.join(args)}))"
LAKES = {'postgres': Postgres, 'duckdb': DuckDB, 'iceberg': Iceberg, 'snowflake': Snowflake}
