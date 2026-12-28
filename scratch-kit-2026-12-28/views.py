import re, sys
s = open(sys.argv[1]).read()
views = set(re.findall(r'\bView\s+"?([\w ]+?)"?\s*\(', s)); tables = set(re.findall(r'\bTable\s+"?([\w ]+?)"?\s*\(', s))
main = re.findall(r'~mainTable\s*\[[^\]]*\]\s*"?([\w.$ ]+?)"?\s*[\n\r]', s) + re.findall(r'~mainTable\s*\[[^\]]*\]([\w.$]+)', s)
short = [m.split('.')[-1].strip() for m in main]
print(len(views), 'views', len(tables), 'tables', len(short), 'main tables written;', sum(1 for m in short if m in views and m not in tables), 'name only a view;', sum(1 for m in short if m in views and m in tables), 'name both')
v = re.findall(r'\bView\s+"?([\w ]+?)"?\s*\((.*?)\n\s*\)', s, re.S)
print('views with ~groupBy', sum('~groupBy' in b for _, b in v), '~filter', sum('~filter' in b for _, b in v), '~distinct', sum('~distinct' in b for _, b in v), 'a join', sum('@' in b for _, b in v))
