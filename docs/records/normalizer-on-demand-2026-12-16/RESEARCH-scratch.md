# Normalizer step 2: research notes (2026-12-17), main at 1fa8e0fb, benchmark model (55 mappings, 892 relational sets)

## R1. Time budget (measured)
JVM, JFR (NormBench profile mode, 20 warm-up + 40 sampled runs), share of the route:
- compile (median 396 ms): typing every body 39% (generated mapping functions ~81% of typing, so ~32% of the route);
  expanding all 55 mappings 19%; reading the PMCD JSON 20%; the record 6% (its view 1.5%); pre-pass 4%;
  integrity (F) 5%; name resolution 5%.
- lambdaReturnType (median 112 ms): reading the PMCD 44%; the record 13% (view 3%); pre-pass 7%; integrity 8%;
  name resolution 8%.
Typing by kind (JVM, NormBench kinds mode, ms per run): $class$ 893 bodies 91.8; $assoc$ 455 9.6; derived properties
1,211 17.3 (146 refused); constraints 348 3.1; views 50 2.3; user functions 44 0.3.
wasm (Node, CPU profile of main's engine module built with names kept), share of the route:
- compile: typing 47.7% (mapping functions ~39 points); expansion 12.4%; GC 13.4%; reader 6.8%; E 6.4%; F 4.9%.
- lambdaReturnType: reader 27.1%; E (pre-pass + record) 18-21%; F integrity 14.3%; GC 15%.
Conclusions:
1. 2b's payoff is real: the generated functions' expansion and typing are about half the compile route, on both.
2. The record's view is 1.5-3%: moving it out of the record is a correctness question, not a speed one.
3. Bind once has no speed role on the five routes (the compile route stops expanding in 2b; the type routes expand
   nothing).
4. After 2b, the type routes' largest costs are the PMCD reader (27-44%), the eager E (18%) and F's integrity (14%).

## R3 groundwork. Reads of the include closure in the expansion (code inventory)
Record questions (ResolvedMapping) and their call sites outside it: set(id) 32; closure() 10; unionOf 7;
inheritanceOf 7; includedSets 4; visibleSets 3; relationalSets 2; enumerationMappingsWithIncludes 2; pairEntries 1;
roots 1: 69 sites.
Bypasses (raw or model-wide): AssociationSynthesis:65 (raw closure walk); MappingLedger.mappedInClosure through
UnionSynthesis.prePassedClosure:930 (includes' pre-passed raw); UnionSynthesis.resolvePin:132 (model-wide
legacySetsWithId: the first audit of #331's M3); MappingValidation.run:69 (duplicate ids); MappingPrePass:117/134
(construction).

## R2. Error coverage of the check in place (measured)
Scratch switch in Compiler.failuresOf/bodyFailures (LITE_SPIKE_CHECK): v0 = main; v1 = no mapping expanded, no
$class$/$assoc$ typed; v2 = v1 plus the M2M sets' $class$ typed.
- Lite's suites (core root, server, compiler, integration, exec, normalizer, edge; compatibility tests and
  tests_as_legend_engine), v1 and v2: ONE failure each, ExpansionOnDemandTest.theCompileCheckExpandsEveryMapping (the
  guard pinning today's mechanism). No test expects an error that only typing the generated functions finds.
- 47 probe models (29 of step 2's, 18 of step 1's), v0/v1/v2 against legend-engine 4.145.0:
  - M2M: v2 = v0 on all 11 (lite and the engine agree on 9; lite refuses a non-Boolean ~filter the engine accepts;
    the engine refuses an enum mapping over an Integer source lite accepts: both older than step 2).
  - Relational: v2 drops 6 refusals the engine does not make (an Integer, Boolean or mixed expression to a String
    property; an unknown dyna function; a class property mapped to a column; a primitive property to a join).
  - Lost by v1/v2 and refused by the engine: a non-Boolean store ~filter (r10) and an unknown main table (step 1's
    unknown-table probe).
- 25 reference probes (one unknown name each), record alone (v1) against the engine:
  - The record misses, only today's typing catches, the engine refuses: unknown ~mainTable table, its database, a
    ~mainTable view; an unknown M2M ~src class. => 2b's record adds these four.
  - Nobody in lite catches, the engine refuses: an EnumerationMapping of an undeclared enum (older gap).
  - Lite refuses, the engine compiles: an Inline set id no set has (older difference).
  - Both compile: an unknown association-mapping source set id; an unknown target set id after a join.
  - Every other kind: both refuse.

## R4. Tolerant builds in practice (measured)
legend-engine's core_relational world (771 mappings), main's tolerant build: 4.5 s, no crash, 11 walls (none a
mapping). 72 mappings carry refusals (104 class, 9 set, 19 association poisons), all lite's own gaps (implicit unions
over multi-set classes, mixed-kind unions, M2M explosion and enum transformers, per-set routing, multi-table joins).
24 mappings include one of them; 23 are named in test files. A walled include (the #330/#331 case) does not occur.

## R3. Bindings prototype: a set by id with its record's verdict (measured)
ResolvedMapping.set(id) replaced by binding(id) -> SetBinding(set, owning mapping, that mapping's record's verdict);
the expansion reads every mapping's record (write() passes them). The compiler flagged exactly 11 call sites: 5 read
a set's shape (kind, extends walk, existence) and keep the set as written; 6 read its content (association ends,
anchors, the pin) and take it only if accepted. The pin no longer falls back model-wide once the set is found.
- Valid models: no change. core normalizer, resolver, integration, root; corpus lean_sql and door_parity (DuckDB):
  green (the two guard failures are the scratch switch and the prototype's mutable field).
- The auditors' 47 probes: 43 answer as main; Q11 refuses with true words ("association 'w::Emp' is not mapped in
  mapping 'w::Outer' (set 'f1' of mapping 'w::Inner' is refused: Can't find column 'LEGALX')"); P4 and Q1b REGRESS:
  a query that never navigates the refused set is refused, because the refusal is thrown while the set's function
  is written, which poisons the whole class. main refuses only a query that navigates it.
- So: verdict-carrying bindings are small (11 sites, enforced by the compiler) and change nothing for valid models;
  a refusal must land on the property that uses the refused set, at use, never on the whole set.

## R5. Strictness: from R2's runs, no test in lite's suites expects a relational type error at compile (v1 and v2
fail only the mechanism guard). The six shapes are the probes' alone; legend-engine compiles all six.
