"""Text after MARK is another team's public file: handed over as `dependencies`, never pasted into one's own text."""
import functools, legend_lite as ll
MARK = '\n//@@another team\'s public file\n'
def apart(f):
    @functools.wraps(f)
    def g(model, *a, **k):
        own, *files = model.split(MARK)
        return f(own, *a, **k, dependencies=files) if files else f(model, *a, **k)
    return g
for n in ('run_query', 'deploy', 'load', 'refresh', 'check'): setattr(ll, n, apart(getattr(ll, n)))
