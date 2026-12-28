p='scripts/corpus/pure_tests.py'
s=open(p,encoding='utf-8').read()
def r(a,b):
    global s
    assert s.count(a)==1,(s.count(a),a[:90]); s=s.replace(a,b)
r('''    # the mapping feature tests' (the second: a union of the sets the first refuses)
    (r"'Embedded' for property '.*' is not supported under ~groupBy|groupByUnionTestMapping' and its includes do not bind",
     "an embedded mapping in a ~groupBy set"),
''','''    # the mapping feature tests'
    (r"'Embedded' for property '.*' is not supported under ~groupBy", "an embedded mapping in a ~groupBy set"),
    (r"^NotImplementedException: property '.*, which is not a ~groupBy key",
     "a link of a ~groupBy set over a column it does not group by"),
    (r"^TypeInferenceException: in function '.*::mapping::groupBy::.*: relation has no column '",
     "a column of a ~groupBy set that it neither groups by nor aggregates"),
    (r"^MappingResolutionException: union key thread '.*' reads column '.*', which no arm's row carries",
     "a union of ~groupBy sets"),
''')
r('''    (r"engine dynafunction 'array_\\w+'", "the store functions over arrays (array_max and the like)"),
''','''    (r"engine dynafunction 'array_\\w+'", "the store functions over arrays (array_max and the like)"),
    (r"engine dynafunction 'parseJson'", "the store function parseJson"),
    (r"Unsupported SQL type 'SEMISTRUCTURED' in extractFromSemiStructured", "a document taken whole out of another"),
''')
r('''    if re.search(r"::testDistinctMapping::(slice|take)TDS$", test):''','''    if re.search(r"::test(Distinct|GroupBy)Mapping::(slice|take)TDS$", test):''')
open(p,'w',encoding='utf-8').write(s)
