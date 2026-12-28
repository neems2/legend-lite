p='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/docs/records/mapping-compile-2026-12-25/scripts/random-models.py'
s=open(p).read()
def one(old,new):
    global s
    assert s.count(old)==1,(s.count(old),old[:90]); s=s.replace(old,new)
one("NT = 4\n","NT = 4\nNV = 5      # the last view is made at random\n")
one("another, and up to four queries (\"#Q\" lines): every kind of set, over each other's joins, blocks, splices and routes.\"\"\"",
    "another, and up to four queries (\"#Q\" lines): every kind of set, over each other's joins, blocks, splices and routes,\nunder filters whose conditions take joins of their own.\"\"\"")
one("        self.sets = {}                       # mapping -> list of set records\n",
    "        self.sets = {}                       # mapping -> list of set records\n        self.filters = []\n")
one("              '  View V3 ( ~filter F3 ~distinct ID: T3.ID, S: T3.S, N: T3.N, F: T3.F, D: T3.D, K: T3.K, L: T3.L )']\n",
    "              '  View V3 ( ~filter F3 ~distinct ID: T3.ID, S: T3.S, N: T3.N, F: T3.F, D: T3.D, K: T3.K, L: T3.L )',\n              self.view('V4')]\n")
one("['V%d' % i for i in range(4)]","['V%d' % i for i in range(NV)]")
assert s.count("'V%d' % r.randrange(4)")==2; s=s.replace("'V%d' % r.randrange(4)","'V%d' % r.randrange(NV)")
one("        t += [')', 'Database r::DB2 ( include r::DB )']\n","        t += self.filters + [')', 'Database r::DB2 ( include r::DB )']\n")
one("    # ---- sets\n",'''    def condition(self, main, end):
        """a filter of the rows of end, over the rows of main: its name, and the joins its condition takes from main and
        the relation they reach, or None"""
        r = self.r
        name = 'X%d' % len(self.filters)
        text = r.choice(['{0}.N > 1', '{0}.N > 1 and {0}.S is not null', 'coalesce({0}.N, 0) > 1 or {0}.K = 1',
                         "not({0}.S = 'x')"]).format(end)
        own = None
        if self.p(0.7):
            there = r.choice(['T%d' % r.randrange(NT)] * 3 + ['V%d' % r.randrange(NV - 1)])
            own = (self.chain(main, there).split(') ')[-1], there)
            named = there if self.p(0.5) else 'T%d' % r.randrange(NT)     # a table the joins do not end at, one in two
            read = r.choice(['isNotNull({0} | {1}.{2})', 'coalesce({0} | {1}.{2}, 0) > 0', '{0} | {1}.{2} > 1',
                             'equal({0} | plus({1}.{2}, 1), 2)']).format(own[0], named, r.choice(['N', 'K', 'ID']))
            text = read if self.p(0.5) else '%s and %s' % (text, read)
        self.filters.append('  Filter %s(%s)' % (name, text))
        return name, own

    def view(self, name):
        r = self.r
        b = 'T%d' % r.randrange(NT)
        t, own = [], None
        x = r.random()
        if x < 0.7:
            end = b if x < 0.3 else 'T%d' % r.randrange(NT)
            f, own = self.condition(b, end)
            t.append('~filter %s%s' % ('' if x < 0.3 else '[r::DB] %s | [r::DB] ' % self.chain(b, end), f))
        if self.p(0.15):
            t.append('~distinct')
        text = '%s | %s.S' % own if own and self.p(0.75) else r.choice(['%s.S', "concat(%s.S, 'x')"]) % b
        return '  View %s ( %s ID: %s.ID PRIMARY KEY, S: %s, %s )' % (
            name, ' '.join(t), b, text, ', '.join('%s: %s.%s' % (c, b, c) for c in 'NFDKL'))

    # ---- sets
''')
one("        if self.p(0.05):\n            t.append('~distinct')\n        grouped = self.p(0.05)\n        if grouped:\n            t.append('~groupBy ( [r::DB] %s.S )' % main)\n",
'''        taken = []                      # joins the set's filter or its group takes, for a line to take too
        if not t and self.p(0.12):
            end = main if self.p(0.35) else 'T%d' % r.randrange(NT)
            f, own = self.condition(main, end)
            t.append('~filter [r::DB] %s%s' % ('' if end == main else '%s | [r::DB] ' % self.chain(main, end), f))
            taken += [own] if own else []
        if self.p(0.05):
            t.append('~distinct')
        grouped = self.p(0.05)
        if grouped:
            there = 'T%d' % r.randrange(NT) if self.p(0.3) else None
            key = '%s.S' % main
            if there:
                taken.append((self.chain(main, there).split(') ')[-1], there))
                key = '%s | %s.S' % (taken[-1][0], there if self.p(0.6) else main)
            t.append('~groupBy ( [r::DB] %s )' % key)
''')
one("        body = self.lines(s['cls'], main, 0, sets, grouped, 0.25 if s.get('extends') else 0.75)\n",
'''        body = self.lines(s['cls'], main, 0, sets, grouped, 0.25 if s.get('extends') else 0.75)
        for i, (joins, there) in enumerate(taken):
            if self.p(0.75):
                body.append('+own%d_%d: String[0..1]: [r::DB] %s | %s.S' % (s['no'], i, joins, there))
''')
open(p,'w').write(s)
