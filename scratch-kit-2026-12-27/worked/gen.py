"""Writes worked-answers/mapped-unsupported.txt: the model, and each query with the answer worked out by hand."""
CHR = "engine dynafunction 'chr' is not supported by this platform yet (DynaFn.CHR; the engine's dialects that register it: docs/engine-dynafunctions.tsv)"
head = '''A line of a class's set that lite does not write yet (`chr`, or a shape of its kind of set): a query that reads the line's
property is refused with the reason, one that does not answers. What makes the set's rows (its filter, its grouping, what
`~distinct` compares) is the whole class's, and no other set of the class answers in its place. A mapping a kind of set.
@@seed kinds
PERSON|1|Ann|65|1|High|A
PERSON|2|Bob|66|2|Low|A
PERSON|3|Cyd|67|null|Low|B
OTHER|7|Una|70|1|Side|C
OTHER|8|Vic|71|2|Back|C
FIRM|1|Acme|70
FIRM|2|Bolt|71
@@model kinds
###Pure
Class g::Person { name: String[1]; initial: String[0..1]; code: Integer[0..1]; address: g::Address[0..1]; firm: g::Firm[0..1]; twice() { $this.name + $this.name }: String[1]; both() { $this.name + $this.initial->toOne() }: String[1]; }
Class g::Address { street: String[0..1]; zone: String[0..1]; owner: g::Firm[0..1]; firm: g::Firm[0..1]; }
Class g::Firm { legal: String[1]; mark: String[0..1]; staff: g::Person[*]; }
Class g::Staff extends g::Person { badge: String[0..1]; }
Class g::Dept { dept: String[1]; total: Integer[0..1]; odd: String[0..1]; firm: g::Firm[0..1]; }
Class g::Shown { label: String[0..1]; letter: String[0..1]; }
Association g::Leads { boss: g::Person[0..1]; led: g::Firm[*]; }
###Relational
Database g::DB
(
  Table PERSON (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), CODE INTEGER, WORKS INTEGER, STREET VARCHAR(20), DEPT VARCHAR(10))
  Table OTHER (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), CODE INTEGER, WORKS INTEGER, STREET VARCHAR(20), DEPT VARCHAR(10))
  Table FIRM (ID INTEGER PRIMARY KEY, LEGAL VARCHAR(20), CODE INTEGER)
  Join PersonFirm (PERSON.WORKS = FIRM.ID)
  Join OtherFirm (OTHER.WORKS = FIRM.ID)
  Join OddFirm (chr(PERSON.CODE) = FIRM.LEGAL)
  Join OddOther (chr(FIRM.CODE) = OTHER.NAME)
  Filter Odd (chr(PERSON.CODE) = 'A')
  Filter OddFirm (chr(FIRM.CODE) = 'F')
  Filter Listed (FIRM.LEGAL = 'Acme')
)
###Mapping
Mapping g::Plain
(
  *g::Person: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, initial: chr([g::DB]PERSON.CODE), code: [g::DB]@OddFirm | FIRM.CODE, firm: [g::DB]@OddFirm, address ( street: [g::DB]PERSON.STREET, zone: chr([g::DB]PERSON.CODE), owner: [g::DB]@OddFirm, firm: [g::DB]@PersonFirm ) }
  *g::Firm: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL, mark: chr([g::DB]FIRM.CODE) }
  *g::Shown: Pure { ~src g::Person label: $src.name, letter: $src.initial }
)
Mapping g::Spliced
(
  *g::Person: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, address () Inline[a], firm ( legal: chr([g::DB]PERSON.CODE), mark: [g::DB]PERSON.DEPT ) Otherwise ([f]: [g::DB]@PersonFirm) }
  *g::Address[a]: Relational { ~mainTable [g::DB]PERSON street: [g::DB]PERSON.STREET, zone: chr([g::DB]PERSON.CODE) }
  *g::Firm[f]: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL }
)
Mapping g::Extended
(
  *g::Person[p]: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, initial: chr([g::DB]PERSON.CODE) }
  *g::Staff[s] extends [p]: Relational { ~mainTable [g::DB]PERSON badge: [g::DB]PERSON.DEPT }
)
Mapping g::Mended
(
  *g::Person[p]: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, initial: chr([g::DB]PERSON.CODE) }
  *g::Staff[s] extends [p]: Relational { ~mainTable [g::DB]PERSON initial: [g::DB]PERSON.DEPT }
)
Mapping g::Grouped
(
  *g::Dept: Relational { ~groupBy([g::DB]PERSON.DEPT) ~mainTable [g::DB]PERSON dept: [g::DB]PERSON.DEPT, total: sum([g::DB]PERSON.CODE), odd: max(chr([g::DB]PERSON.CODE)), firm: [g::DB]@PersonFirm }
  *g::Firm: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL }
)
Mapping g::GroupedByOne ( *g::Dept: Relational { ~groupBy(chr([g::DB]PERSON.CODE)) ~mainTable [g::DB]PERSON dept: chr([g::DB]PERSON.CODE), total: sum([g::DB]PERSON.CODE) } )
Mapping g::Distinct ( *g::Person: Relational { ~distinct ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, initial: chr([g::DB]PERSON.CODE) } )
Mapping g::Filtered
(
  *g::Person[a]: Relational { ~filter [g::DB]Odd ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME }
  g::Person[b]: Relational { ~mainTable [g::DB]OTHER name: [g::DB]OTHER.NAME }
)
Mapping g::FilteredIncluded ( include g::Filtered )
Mapping g::IncludedTwice ( include g::Mended include g::Filtered )
Mapping g::FilteredFirm
(
  *g::Person: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, firm: [g::DB]@PersonFirm }
  *g::Firm[a]: Relational { ~filter [g::DB]OddFirm ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL }
  g::Firm[b]: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL }
)
Mapping g::Union
(
  *g::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) }
  g::Person[a]: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, initial: chr([g::DB]PERSON.CODE), firm: [g::DB]@OddFirm, address ( street: [g::DB]PERSON.STREET, zone: chr([g::DB]PERSON.CODE), owner: [g::DB]@PersonFirm ) }
  g::Person[b]: Relational { ~mainTable [g::DB]OTHER name: [g::DB]OTHER.NAME, initial: [g::DB]OTHER.DEPT, firm: [g::DB]@OtherFirm, address ( street: [g::DB]OTHER.STREET, zone: [g::DB]OTHER.DEPT, owner: [g::DB]@OtherFirm ) }
  *g::Firm: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL }
)
Mapping g::Mixed
(
  *g::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) }
  g::Person[a]: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, initial: chr([g::DB]PERSON.CODE) }
  g::Person[b]: Pure { ~src g::Firm name: $src.legal, initial: $src.mark }
  *g::Firm: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL, mark: [g::DB]FIRM.LEGAL }
)
Mapping g::MixedFiltered
(
  *g::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) }
  g::Person[a]: Relational { ~filter [g::DB]Odd ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME }
  g::Person[b]: Pure { ~src g::Firm name: $src.legal }
  *g::Firm: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL }
)
Mapping g::Subtypes
(
  *g::Person: Operation { meta::pure::router::operations::inheritance_OperationSetImplementation_1__SetImplementation_MANY_() }
  *g::Staff: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, badge: chr([g::DB]PERSON.CODE), initial: chr([g::DB]PERSON.CODE) }
)
Mapping g::Cast
(
  *g::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) }
  *g::Staff[a]: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, address ( street: [g::DB]PERSON.STREET, zone: chr([g::DB]PERSON.CODE) ) }
  g::Staff[b]: Relational { ~mainTable [g::DB]OTHER name: [g::DB]OTHER.NAME, address ( street: [g::DB]OTHER.STREET, zone: [g::DB]OTHER.DEPT ) }
  *g::Firm: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL, staff[a]: [g::DB]@PersonFirm, staff[b]: [g::DB]@OtherFirm }
)
Mapping g::Aggregated
(
  *g::Person: AggregationAware { Views: [ ( ~modelOperation: { ~canAggregate true, ~groupByFunctions ( $this.name ), ~aggregateValues ( ( ~mapFn: $this.code, ~aggregateFn: $mapped->sum() ) ) }, ~aggregateMapping: Relational { ~mainTable [g::DB]OTHER name: [g::DB]OTHER.NAME, code: [g::DB]OTHER.CODE } ) ], ~mainMapping: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, code: [g::DB]PERSON.CODE, initial: chr([g::DB]PERSON.CODE) } }
)
Mapping g::Routed
(
  *g::Person: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, firm[f]: [g::DB]@PersonFirm, address ( street: [g::DB]PERSON.STREET, firm[h]: [g::DB]@PersonFirm ) }
  *g::Firm[f]: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL }
  g::Firm[h]: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL }
)
Mapping g::Modelled
(
  *g::Person: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, initial: [g::DB]PERSON.DEPT }
  *g::Shown: Pure { ~src g::Person label: $src.name, letter*: $src.initial }
)
Mapping g::ModelledLocal
(
  *g::Person: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, initial: [g::DB]PERSON.DEPT }
  *g::Shown: Pure { ~src g::Person +letter: String[0..1]: $src.name, label: $src.name }
)
Mapping g::UnionFiltered
(
  *g::Person: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) }
  g::Person[a]: Relational { ~filter [g::DB]Odd ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME }
  g::Person[b]: Relational { ~mainTable [g::DB]OTHER name: [g::DB]OTHER.NAME }
  *g::Firm: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL, staff[a]: [g::DB]@PersonFirm, staff[b]: [g::DB]@OtherFirm }
)
Mapping g::TwoLines
(
  *g::Person: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, firm[f]: [g::DB]@OddFirm, firm[h]: [g::DB]@PersonFirm }
  *g::Firm[f]: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL }
  g::Firm[h]: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL }
)
Mapping g::Chained ( *g::Person: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, initial: [g::DB]@PersonFirm > @OddOther | OTHER.NAME, code: [g::DB]@PersonFirm | FIRM.CODE } )
Mapping g::FilteredByJoin ( *g::Person: Relational { ~filter [g::DB]@OddFirm | [g::DB]Listed ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME, code: [g::DB]@OddFirm | FIRM.CODE } )
Mapping g::Associated
(
  *g::Person: Relational { ~mainTable [g::DB]PERSON name: [g::DB]PERSON.NAME }
  *g::Firm: Relational { ~mainTable [g::DB]FIRM legal: [g::DB]FIRM.LEGAL }
  g::Leads: Relational { AssociationMapping ( boss: [g::DB]@OddFirm, led: [g::DB]@OddFirm ) }
)
Mapping g::AssociatedIncluded ( include g::Associated )
###Connection
RelationalDatabaseConnection g::C { store: g::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
'''
MAPPINGS = "Plain Spliced Extended Mended Grouped GroupedByOne Distinct Filtered FilteredIncluded Union Mixed MixedFiltered IncludedTwice FilteredFirm Cast Aggregated Subtypes Routed Modelled ModelledLocal UnionFiltered TwoLines Chained FilteredByJoin Associated AssociatedIncluded".split()
head += "".join(f"Runtime rt::{m} {{ mappings: [ g::{m} ]; connections: [ g::DB: [ c: g::C ] ]; }}\n" for m in MAPPINGS)
head += "Runtime rt::Both { mappings: [ g::Filtered, g::Mended ]; connections: [ g::DB: [ c: g::C ] ]; }\n"
out = [head]
def q(mapping, name, query, *answer):
    out.append(f"@@q kinds {mapping}_{name} rt::{mapping}\n{query}\n@@a\n" + "".join(a + "\n" for a in answer))
def read(cls, path): return f"g::{cls}.all()->project([x|$x.{path}],['v'])"
def fetch(cls, tree): return f"g::{cls}.all()->graphFetch(#{{g::{cls}{{{tree}}}}}#)->serialize(#{{g::{cls}{{{tree}}}}}#)"
SEVERAL = CHR + "; class is mapped through multiple set IDs; .all() over multi-set mappings (implicit union) is a roadmap feature"
def unmapped(m, cls="Person", why=CHR, of=""): return f"!! MappingResolutionException: class 'g::{cls}'{of} is not mapped in mapping 'g::{m}' ({why})"
def unsupported(prop, cls, why=CHR): return f"!! NotImplementedException: property '{prop}' of 'g::{cls}' is not supported: {why}"
chr_ = lambda m, c: CHR
PEOPLE = ["[Ann]", "[Bob]", "[Cyd]"]
q("Plain", "name", read("Person", "name"), *PEOPLE)
q("Plain", "initial", read("Person", "initial"), unsupported("initial", "Person"))
q("Plain", "filtered_by_it", "g::Person.all()->filter(x|$x.initial == 'A')->project([x|$x.name],['v'])", unsupported("initial", "Person"))
q("Plain", "sorted_by_it", "g::Person.all()->sortBy(x|$x.initial)->project([x|$x.name],['v'])", unsupported("initial", "Person"))
q("Plain", "derived", read("Person", "twice()"), "[AnnAnn]", "[BobBob]", "[CydCyd]")
q("Plain", "derived_of_it", read("Person", "both()"), unsupported("initial", "Person"))
q("Plain", "joined", read("Person", "code"), unsupported("code", "Person"))
q("Plain", "link", read("Person", "firm.legal"), unsupported("firm", "Person"))
q("Plain", "link_absent", "g::Person.all()->filter(x|$x.firm->isEmpty())->project([x|$x.name],['v'])", unsupported("firm", "Person"))
q("Plain", "link_exists", "g::Person.all()->filter(x|$x.firm->exists(f|$f.legal == 'Acme'))->project([x|$x.name],['v'])", unsupported("firm", "Person"))
q("Plain", "link_counted", read("Person", "firm->size()"), unsupported("firm", "Person"))
q("Plain", "street", read("Person", "address.street"), "[High]", "[Low]", "[Low]")
q("Plain", "zone", read("Person", "address.zone"), unsupported("zone", "Address"))
q("Plain", "owner", read("Person", "address.owner.legal"), unsupported("owner", "Address"))
q("Plain", "firm_of_the_address", read("Person", "address.firm.legal"), "[Acme]", "[Bolt]", "[null]")
q("Plain", "mark_of_the_firm", read("Person", "address.firm.mark"), unsupported("mark", "Firm"))
q("Plain", "fetch", fetch("Person", "name,address{street}"), *[f'[{{"name":"{n}","address":{{"street":"{s}"}}}}]' for n, s in (("Ann","High"),("Bob","Low"),("Cyd","Low"))])
q("Plain", "fetch_it", fetch("Person", "name,initial"), unsupported("initial", "Person"))
q("Plain", "fetch_zone", fetch("Person", "name,address{zone}"), unsupported("zone", "Address"))
q("Plain", "fetch_link", fetch("Person", "name,firm{legal}"), unsupported("firm", "Person"))
q("Plain", "through_a_model", read("Shown", "label"), *PEOPLE)
q("Plain", "through_a_model_it", read("Shown", "letter"), unsupported("initial", "Person"))
q("Spliced", "street", read("Person", "address.street"), "[High]", "[Low]", "[Low]")
q("Spliced", "zone", read("Person", "address.zone"), unsupported("zone", "Address"))
q("Spliced", "other_leaf", read("Person", "firm.mark"), "[A]", "[A]", "[B]")
q("Spliced", "leaf", read("Person", "firm.legal"), unsupported("legal", "Firm"))
q("Extended", "name", read("Staff", "name"), *PEOPLE)
q("Extended", "badge", read("Staff", "badge"), "[A]", "[A]", "[B]")
q("Extended", "initial", read("Staff", "initial"), unsupported("initial", "Staff"))
q("Mended", "own_line", read("Staff", "initial"), "[A]", "[A]", "[B]")
q("Mended", "parents", read("Person", "initial"), unsupported("initial", "Person"))
q("Grouped", "total", "g::Dept.all()->project([x|$x.dept,x|$x.total],['d','t'])", "[A, 131]", "[B, 67]")
q("Grouped", "odd", read("Dept", "odd"), unsupported("odd", "Dept"))
q("Grouped", "link", read("Dept", "firm.legal"), unsupported("firm", "Dept", "~groupBy Join PM 'firm' joins on column 'WORKS', which is not a ~groupBy key — a grouped set cannot be navigated on a non-key; mapping=g::Grouped"))
q("GroupedByOne", "total", read("Dept", "total"), unmapped("GroupedByOne", "Dept"))
q("Distinct", "name", read("Person", "name"), unmapped("Distinct", "Person"))
q("Filtered", "name", read("Person", "name"), unmapped("Filtered", "Person", SEVERAL))
q("FilteredIncluded", "name", read("Person", "name"), unmapped("FilteredIncluded", "Person", SEVERAL))
q("IncludedTwice", "name", read("Person", "name"), unmapped("IncludedTwice", "Person", SEVERAL))
q("Both", "name", read("Person", "name"), "!! MappingResolutionException: runtime 'rt::Both' has 2 mappings binding class 'g::Person' (of 2 candidates); class-query dispatch needs exactly one")
q("FilteredFirm", "name", read("Person", "name"), *PEOPLE)
q("FilteredFirm", "link", read("Person", "firm.legal"), unmapped("FilteredFirm", "Firm", SEVERAL))
def cast(path): return f"g::Firm.all()->project([x|$x.legal, x|$x.staff->subType(@g::Staff).{path}],['f','v'])"
q("Cast", "name", cast("name"), "[Acme, Ann]", "[Acme, Una]", "[Bolt, Bob]", "[Bolt, Vic]")
q("Cast", "street", cast("address.street"), "[Acme, High]", "[Acme, Side]", "[Bolt, Back]", "[Bolt, Low]")
q("Cast", "zone", cast("address.zone"), unsupported("zone", "Address"))
q("Aggregated", "name", read("Person", "name"), *PEOPLE)
q("Aggregated", "initial", read("Person", "initial"), unsupported("initial", "Person"))
q("Aggregated", "total", "g::Person.all()->groupBy([x|$x.name],[agg(x|$x.code,y|$y->sum())],['n','c'])", "[Una, 70]", "[Vic, 71]")
ALL = PEOPLE + ["[Una]", "[Vic]"]
q("Union", "name", read("Person", "name"), *ALL)
q("Union", "initial", read("Person", "initial"), unsupported("initial", "Person"))
q("Union", "link", read("Person", "firm.legal"), unsupported("firm", "Person"))
q("Union", "street", read("Person", "address.street"), "[Back]", "[High]", "[Low]", "[Low]", "[Side]")
q("Union", "zone", read("Person", "address.zone"), unsupported("zone", "Address"))
q("Union", "owner_of_the_address", read("Person", "address.owner.legal"), "[Acme]", "[Acme]", "[Bolt]", "[Bolt]", "[null]")
q("Mixed", "name", read("Person", "name"), "[Acme]", "[Ann]", "[Bob]", "[Bolt]", "[Cyd]")
q("Mixed", "initial", read("Person", "initial"), unsupported("initial", "Person"))
q("MixedFiltered", "name", read("Person", "name"), unmapped("MixedFiltered", of=" set 'a'"))
q("Subtypes", "name", read("Person", "name"), *PEOPLE)
q("Subtypes", "initial", read("Person", "initial"), unsupported("initial", "Staff"))
q("Subtypes", "badge", read("Staff", "badge"), unsupported("badge", "Staff"))
q("Routed", "name", "g::Person.all()->project([x|$x.name,x|$x.address.street],['n','s'])", "[Ann, High]", "[Bob, Low]", "[Cyd, Low]")
q("Routed", "link", read("Person", "firm.legal"), unsupported("firm", "Person", "property 'firm' is routed under two owners, 'g::Person' and 'g::Address', in one class mapping; routes are keyed by property name; mapping=g::Routed"))
q("Routed", "link_in_the_address", read("Person", "address.firm.legal"), unsupported("firm", "Address", "property 'firm' is routed under two owners, 'g::Person' and 'g::Address', in one class mapping; routes are keyed by property name; mapping=g::Routed"))
q("Modelled", "label", read("Shown", "label"), *PEOPLE)
q("Modelled", "letter", read("Shown", "letter"), unsupported("letter", "Shown", "M2M explosion 'letter*' is a roadmap feature (index-aligned zip fan-out — one target instance per source element); mapping=g::Modelled"))
q("ModelledLocal", "label", read("Shown", "label"), *PEOPLE)
q("ModelledLocal", "letter", read("Shown", "letter"), unsupported("letter", "Shown", "M2M local mapping property '+letter' collides with a declared property of 'g::Shown' — locals are distinct (engine) and the shared binding table cannot hold both; mapping=g::ModelledLocal"))
q("UnionFiltered", "name", read("Person", "name"), f"!! MappingResolutionException: operation 'g::Person' names member set 'a', which mapping 'g::UnionFiltered' and its includes do not bind ({CHR})")
q("UnionFiltered", "legal", read("Firm", "legal"), "[Acme]", "[Bolt]")
q("UnionFiltered", "link", read("Firm", "staff.name"), f"!! NotImplementedException: the class mapping 'g::Person' of g::UnionFiltered is not supported: {CHR}")
q("TwoLines", "name", read("Person", "name"), *PEOPLE)
q("TwoLines", "link", read("Person", "firm.legal"), unsupported("firm", "Person"))
q("Chained", "first_hop", read("Person", "code"), "[70]", "[71]", "[null]")
q("Chained", "second_hop", read("Person", "initial"), unsupported("initial", "Person"))
q("FilteredByJoin", "name", read("Person", "name"), unmapped("FilteredByJoin"))
q("Associated", "name", read("Person", "name"), *PEOPLE)
q("Associated", "link", read("Firm", "boss.name"), f"!! MappingResolutionException: association 'g::Leads' is not mapped in mapping 'g::Associated' ({CHR})")
q("AssociatedIncluded", "name", read("Person", "name"), *PEOPLE)
q("AssociatedIncluded", "link", read("Firm", "boss.name"), f"!! MappingResolutionException: association 'g::Leads' is not mapped in mapping 'g::AssociatedIncluded' ({CHR})")
import sys
open(sys.argv[1], "w", encoding="utf-8").write("".join(out))
