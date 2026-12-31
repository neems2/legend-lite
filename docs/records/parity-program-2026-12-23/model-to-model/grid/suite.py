# suite.py: the use-case suite that CI runs (core's UseCasesTest and UseCasesOnEveryDatabaseTest; the files of
# core/src/test/resources/use-cases). It needs the ask tool (../ask/ask.sh: a build of this checkout's core).
#
#   suite.py file <name> <note> <questions.q>...   a file of the suite from question files, each model and question
#                                                  once, with no answers yet; its name goes last in FILES.txt
#   suite.py sheets                                the five sheets' files, from what grid.py and lists.py wrote
#   suite.py record <build>                        every file asked of <build> on DuckDB, H2 and SQLite, twice; the
#                                                  answers, the lanes' floor lines and KNOWN.txt written from them
#   suite.py plans <build>                         use-cases/plans: what each other database refuses to plan
#   suite.py changes [<git ref>]                   what this checkout's recorded answers change of <git ref>'s (main's):
#                                                  by file and kind, and each answer of <git ref>'s that moved
#
# A question whose answer changes from one run to the next, on any database, and one whose rows a database cannot
# load, is taken out of its file and written into use-cases/LEFT-OUT.txt: a test cannot hold it, and it stays out.
import collections, datetime, io, json, os, re, subprocess, sys
HERE = os.path.dirname(os.path.abspath(__file__)) + '/'
REPO = subprocess.check_output(['git', '-C', HERE, 'rev-parse', '--show-toplevel'], text=True).strip() + '/'
T = REPO + 'core/src/test/'
U = T + 'resources/use-cases/'
ASK = os.environ.get('ASK_SH', HERE + '../ask/ask.sh')
SHEETS = [('sheet-model-to-model', 'grid.q', 'The model-to-model sheet: the ways a mapping fills a property, read every usual way.'),
          ('sheet-lists', 'lists.q', 'The lists sheet: the ways to write a list of an object, read every usual way.'),
          ('sheet-model-to-model-dirty', 'grid.dirty.q', 'The model-to-model sheet over rows a careless source holds: a value '
           'that must be there missing, an object named that is not there, a row twice. No oracle: what lite answers.'),
          ('sheet-lists-dirty', 'lists.dirty.q', 'The lists sheet over rows a careless source holds. No oracle: what lite answers.'),
          ('sheet-model-to-model-mixed', 'grid.mixed.q', 'The model-to-model sheet, the people from records and their orders '
           'from tables through an association.')]


def files():
    return io.open(U + 'FILES.txt', encoding='utf-8').read().split()


def listed(name):
    """<name> is in FILES.txt, last if it was not there."""
    if name not in files():
        io.open(U + 'FILES.txt', 'a', encoding='utf-8').write(name + '\n')


def parse(path):
    """[(kind, head words, body lines)] of a question file; its first line is free text."""
    out = []
    for l in io.open(path, encoding='utf-8', errors='replace').read().split('\n')[1:]:
        if l.startswith('@@'):
            w = l[2:].split()
            out.append((w[0], w[1:], []))
        elif out and l.strip():
            out[-1][2].append(l.rstrip())
    return out


def write(name, note, sources):
    models = {}; used = set(); order = []; byname = {}; left = []
    for path in sources:
        seeds = {}; local = {}
        for kind, head, body in parse(path):
            if kind == 'seed':
                seeds[head[0]] = body
            elif kind == 'model':
                text = '\n'.join(body)
                if re.search(r'type:\s*(?!DuckDB)[A-Za-z]+;\s*specification', text):
                    left.append((path, head[0], 'another database')); continue
                key = ('\n'.join(seeds.get(head[0], [])), text)
                if key not in models:
                    n = head[0]; i = 1
                    while n in used:
                        i += 1; n = '%s_%d' % (head[0], i)
                    used.add(n); models[key] = n
                    order.append([n, seeds.get(head[0]), body, []]); byname[n] = order[-1]
                local[head[0]] = models[key]
            elif kind == 'q' and head[0] in local:
                assert len(body) == 1, (path, head, body)
                qs = byname[local[head[0]]][3]; text = body[0].strip()
                if head[1].endswith('SQL') or head[1].endswith('TRACE'):
                    continue
                if re.search(r'\b(now|today)\(\)', text):
                    left.append((path, head[0] + '/' + head[1], 'reads the clock')); continue
                if any(t == text and r == head[2] for _, r, t in qs):
                    continue
                n = head[1]; i = 1
                while any(q == n for q, _, _ in qs):
                    i += 1; n = '%s_%d' % (head[1], i)
                qs.append((n, head[2], text))
    out = [note]; nq = 0
    for n, seed, model, qs in order:
        if not qs:
            continue
        if seed is not None:
            out += ['@@seed ' + n] + seed
        out += ['@@model ' + n] + model
        for q, r, t in qs:
            out += ['@@q %s %s %s' % (n, q, r), t, '@@a']; nq += 1
    os.makedirs(U, exist_ok=True)
    io.open(U + name + '.txt', 'w', encoding='utf-8').write('\n'.join(out) + '\n')
    listed(name)
    print('%-28s %4d models %5d questions' % (name, sum(1 for o in order if o[3]), nq))
    for x in left:
        print('     left out:', os.path.basename(x[0]), x[1], x[2])


def questions(name):
    """The file without its answers, for the ask tool."""
    ls = io.open(U + name + '.txt', encoding='utf-8').read().rstrip('\n').split('\n'); out = []; i = 0
    while i < len(ls):
        if ls[i].startswith('@@a') or ls[i].startswith('@@wrong'):
            i += 1
            while i < len(ls) and not ls[i].startswith('@@'): i += 1
            continue
        out.append(ls[i]); i += 1
    return '\n'.join(out) + '\n'


def answers(text):
    """question -> the answer as the test says it; None where it is more than one line."""
    out = {}; last = None
    for l in text.split('\n'):
        m = re.match(r'([A-Za-z0-9_]+/\S+) = (.*)$', l)
        if m:
            v = m.group(2)
            if v.startswith('!! '):
                v = re.sub(r'\s+', ' ', v)
                if v.startswith('!! DataError: '):
                    v = re.sub(r'payload [0-9a-f]+ \(\d+ characters\)', 'payload', v)
            else:
                v = '\n'.join(v.split('<<ROW>>')) if v else ''
            out[m.group(1)] = v; last = m.group(1)
        elif l.strip() and last is not None and not l.startswith('Picked up'):
            out[last] = None
    return out


def asked(build, name, tmp):
    """{db: [run 1's answers, run 2's]}"""
    q = tmp + name + '.q'
    io.open(q, 'w', encoding='utf-8').write(questions(name))
    env = dict(os.environ, ROWS='<<ROW>>', T='3000')
    got = {db: [] for db in ('duck', 'h2', 'sqlite')}
    for run in (1, 2):
        ps = {db: subprocess.Popen(['bash', ASK, build, q] + ([] if db == 'duck' else [db]), env=env,
                                   stdout=subprocess.PIPE, stderr=subprocess.DEVNULL) for db in got}
        for db, p in ps.items():
            got[db].append(answers(p.communicate()[0].decode('utf-8', 'replace').replace('\0', '')))
    return got


def verdicts(build, tmp):
    """The sheets' answers judged against legend-pure's (compare.py, compare_lists.py): question -> verdict. Judged on
    the rows as DuckDB gives them, so a wrong one may be of the order alone, which the test does not hold."""
    out = {}
    env = dict(os.environ, T='3000'); env.pop('ROWS', None)
    for name, x, script, v in (('sheet-model-to-model', 'lite.%s.duck.x', 'compare.py', 'verdict.%s.duck.json'),
                               ('sheet-lists', 'lite.lists.%s.duck.x', 'compare_lists.py', 'verdict.lists.%s.duck.json')):
        if name not in files():
            continue
        said = subprocess.run(['bash', ASK, build, tmp + name + '.q'], env=env, stdout=subprocess.PIPE,
                              stderr=subprocess.DEVNULL).stdout
        io.open(HERE + x % build, 'wb').write(said.replace(b'\0', b''))
        subprocess.check_output([sys.executable, HERE + script, build, 'duck'])
        out[name] = json.load(open(HERE + v % build))
    return out


def record(build):
    tmp = '/tmp/use-cases.%d/' % os.getpid(); os.makedirs(tmp)
    names = files()
    got = {}
    for f in names:
        got[f] = asked(build, f, tmp)
        print('asked', f, {db: len(r[0]) for db, r in got[f].items()}); sys.stdout.flush()
    judged = verdicts(build, tmp)
    today = datetime.date.today().isoformat()
    known = []; n = 0; floor = {'h2': [], 'sqlite': []}; recorded = {}
    out_of = collections.OrderedDict()
    if os.path.exists(U + 'LEFT-OUT.txt'):
        for x in io.open(U + 'LEFT-OUT.txt', encoding='utf-8').read().rstrip('\n').split('\n'):
            out_of[x.split('\t')[0]] = x
    for f in names:
        ls = io.open(U + f + '.txt', encoding='utf-8').read().rstrip('\n').split('\n')
        out = []; i = 0; here = collections.Counter()
        while i < len(ls):
            l = ls[i]
            if not l.startswith('@@q '):
                if l.startswith('@@a') or l.startswith('@@wrong'):
                    i += 1
                    while i < len(ls) and not ls[i].startswith('@@'): i += 1
                    continue
                out.append(l); i += 1; continue
            _, model, name = l.split()[:3]; k = model + '/' + name; query = ls[i + 1]; i += 2
            said = {db: [r.get(k) for r in got[f][db]] for db in got[f]}
            every = [x for db in said for x in said[db]]
            key = '%s: %s' % (f, k)
            if key not in out_of and (any(x is None for x in every) or any(said[db][0] != said[db][1] for db in said)):
                out_of[key] = '%s\tnot the same from one run to the next\t%s' % (key, query[:150])
            if key not in out_of and any(x.startswith('!! SEED ') for x in every):
                out_of[key] = '%s\tits rows cannot be loaded\t%s' % (key, next(x for x in every if x.startswith('!! SEED '))[8:158])
            if key in out_of:
                here['left out'] += 1
                continue
            d = said['duck'][0]
            assert not any(x.startswith('@@') for x in d.split('\n')) and d == d.strip(), (f, k)
            n += 1
            out += [l, query, '@@a'] + ([d] if d else [])
            recorded[(f, k)] = d
            wrong = None
            if judged.get(f, {}).get(k) == 'WRONG':
                wrong = 'not what legend-pure answers'
            if f == 'sheet-model-to-model-mixed' and not d.startswith('!! ') and name != 'checked':
                alone = model[:-1] + 'T/' + name
                t = recorded.get(('sheet-model-to-model', alone))
                if t is not None and judged.get('sheet-model-to-model', {}).get(alone) == 'ok' and t != d:
                    wrong = 'not the answer of the same question asked of tables alone'
            if wrong:
                out.append('@@wrong ' + wrong)
            kind = 'wrong' if wrong else 'fails inside' if d.startswith('!! DataError: ') else 'refused' if d.startswith('!! ') else None
            here[kind or 'answers'] += 1
            if kind:
                known.append('%s: %s\t%s\t%s' % (f, k, kind, (wrong if wrong else d[3:])[:110]))
            for lane in floor:
                s = said[lane][0]
                if s != d:
                    msg = re.sub(r'\s+', ' ', '%s: %s answers %s to %s' % (f, k, s[:90], query)).strip()[:120]
                    floor[lane].append((n, msg)); here[lane] += 1
        print('%-28s %s' % (f, dict(here)))
        io.open(U + f + '.txt', 'w', encoding='utf-8').write('\n'.join(out) + '\n')
    io.open(U + 'KNOWN.txt', 'w', encoding='utf-8').write('\n'.join(known) + '\n')
    for lane, lines in floor.items():
        p = T + 'resources/lanes/%s.txt' % lane
        text = io.open(p, encoding='utf-8').read()
        rows = text.rstrip('\n').split('\n')
        # a line whose question answers the lane as it did keeps its date and its note
        was = {x.split('): ', 1)[1]: x.split('\t', 1)[1].split('): ', 1)[0] for x in rows if x.startswith('UseCasesTest#')}
        new = ['UseCasesTest#answers[#%d]\t%s): %s' % (i, was.get(msg, 'measured %s (a new test' % today), msg) for i, msg in lines]
        io.open(p, 'w', encoding='utf-8').write('\n'.join([x for x in rows if not x.startswith('UseCasesTest#')] + new)
                                                 + ('\n' if text.endswith('\n') else ''))
    io.open(U + 'LEFT-OUT.txt', 'w', encoding='utf-8').write(''.join(x + '\n' for x in out_of.values()))
    print('recorded', n, 'questions; left out', len(out_of))


def plans(build):
    run = subprocess.check_output(['bash', '-c', 'r=$(git -C "$(dirname "%s")" rev-parse --show-toplevel)/bazel-bin/core/'
                                   'core_tests_integration.runfiles; echo "$(dirname "$(readlink -f "$(find "$r"/rules_java++toolchains+remotejdk*/bin/java | head -1)")")";'
                                   ' find -L "$r" -name "*.jar" | sort | tr "\\n" ":"' % ASK], text=True).split('\n')
    jdk, jars = run[0], run[1]
    build_dir = os.environ.get('ASK', '/tmp/ask-lite') + '/' + build
    out = '/tmp/use-cases.plans.%d/' % os.getpid(); os.makedirs(out + 'res')
    os.symlink(U.rstrip('/'), out + 'res/use-cases')
    env = {k: v for k, v in os.environ.items() if k != 'JAVA_TOOL_OPTIONS'}
    here = T + 'java/com/legend/'
    subprocess.check_call([jdk + '/javac', '-proc:none', '-nowarn', '-d', out + 'cls', '-cp', build_dir + ':' + jars,
                           here + 'testing/RecordedAnswers.java', here + 'planner/UseCasesOnEveryDatabaseTest.java'], env=env)
    os.makedirs(U + 'plans', exist_ok=True)
    subprocess.check_call([jdk + '/java', '-Xmx1400m', '-cp', out + 'cls:' + out + 'res:' + build_dir + ':' + jars,
                           'com.legend.planner.UseCasesOnEveryDatabaseTest', U + 'plans'], env=env)


def recorded(text):
    """question -> (answer, whether marked wrong, query) of a file's text."""
    ls = text.rstrip('\n').split('\n'); out = collections.OrderedDict(); i = 0
    while i < len(ls):
        if not ls[i].startswith('@@q '):
            i += 1; continue
        w = ls[i].split(); j = i + 3
        while j < len(ls) and not ls[j].startswith('@@'): j += 1
        out[w[1] + '/' + w[2]] = ('\n'.join(ls[i + 3:j]), j < len(ls) and ls[j].startswith('@@wrong'), ls[i + 1])
        i = j
    return out


def kind(answer):
    return 'fails inside' if answer.startswith('!! DataError: ') else 'refused' if answer.startswith('!! ') else 'answer'


def changes(ref):
    moved = []; total = collections.Counter()
    for f in files():
        path = 'core/src/test/resources/use-cases/%s.txt' % f
        try:
            before = recorded(subprocess.check_output(['git', '-C', REPO, 'show', '%s:%s' % (ref, path)],
                                                      stderr=subprocess.DEVNULL).decode('utf-8'))
        except subprocess.CalledProcessError:
            before = {}
        now = recorded(io.open(U + f + '.txt', encoding='utf-8').read()); here = collections.Counter()
        for k, (answer, wrong, query) in now.items():
            if k not in before:
                here['new'] += 1
            elif before[k][0] == answer:
                here['same'] += 1
            else:
                here['%s -> %s' % (kind(before[k][0]), kind(answer))] += 1
                if kind(before[k][0]) == 'answer':
                    moved.append((f, k, before[k], answer, query))
        here['gone'] += sum(1 for k in before if k not in now)
        total.update(here)
        print('%-28s %s' % (f, ', '.join('%s %d' % x for x in sorted(here.items()) if x[1])))
    print('%-28s %s' % ('all', ', '.join('%s %d' % x for x in sorted(total.items()) if x[1])))
    print('answers of %s that moved: %d' % (ref, len(moved)))
    for f, k, (was, wrong, _), answer, query in moved:
        print('  %s: %s%s\n      %s\n      was %s\n      now %s' % (f, k, ' (known wrong)' if wrong else '', query[:160],
                                                                 was.replace('\n', ' ')[:140], answer.replace('\n', ' ')[:140]))


if __name__ == '__main__':
    what = sys.argv[1]
    if what == 'file':
        write(sys.argv[2], sys.argv[3], sys.argv[4:])
    elif what == 'sheets':
        for name, q, note in SHEETS:
            write(name, note, [HERE + q])
    elif what == 'record':
        record(sys.argv[2])
    elif what == 'plans':
        plans(sys.argv[2])
    elif what == 'changes':
        changes(sys.argv[2] if len(sys.argv) > 2 else 'origin/main')
