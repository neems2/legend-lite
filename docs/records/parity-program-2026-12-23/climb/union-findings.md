# Unions: what the spike found (2026-12-24)

Step 4 of `docs/designs/2026-12-23-model-to-model-as-source-queries.md`, on `claude/parity-corpus-growth` over the
nested JSON. **A spike, not for merging.** With the rows route throwing, everything below is the rule's own answer.

**The result.** The rule holds, with one addition. "Each member answers, then the rows are put together" is enough for a
query that starts at a union. A navigation to a union needs a second statement of it: members that keep different objects
of one class are one set.

| Measure (DuckDB) | Right | Not |
|---|---|---|
| `c_union.txt`, 34 queries | 30: 11 as `main`, 17 `main` refuses, 2 `main` gets wrong | 4 refused; `main` refuses them too |
| the matrix's 35 union services | 32 | 3 refused, none about unions |
| XStoreUnion, 4 corpus tests | 4 | |
| the stress tests | 29 gained: the matrix's 27 and `CM_M2M_Union_Included_Graph`, `..._Filter_Where_Graph` | none lost |
| the 334 Pure tests | | none lost |

## The rule, by operation

`UnionQueries` holds it. What a sort, a cut or a filter above a cut reads of an object is a column of each member's own
answer, so those are done over the rows.

| Operation | The rule | Ran |
|---|---|---|
| filter | given to each member | yes; above a cut, over the rows |
| projection | the members' projections, concatenated | yes |
| graph fetch, checked too | each member's fetch put together, order columns beside each object | yes; the row written twice is gone |
| sort, limit, drop, slice, `first()` | over the rows | yes, two sorts and a cut then a filter too |
| `groupBy`, `size`, `isEmpty` | over the rows | yes, grouped by an object's property too |
| `map` to a property, a hop to a child | each member's own | yes |
| a relational member beside a Pure one | its own query, unchanged | yes |
| a property one member does not map | an empty value there | yes; refused where the query says `toOne()` |
| a navigation to a union, members' filters apart | one set: the filter is either's, each property the line of the member that keeps the object | yes: fetch, project, filter, children |

"Apart" is read from the text: the filters set the same property equal to different literals.

## Not solved

| What | Probe | Why |
|---|---|---|
| a navigation to members that may both keep an object | `nav_both`, `nav_both_project` | the object is there twice, once a member; one set gives it once |
| members apart by a comparison (`k > 1`, `k <= 1`) | `nav_compare` | no literal shows it; refused, not guessed |
| a list projected after a cut | `cut_parts` | it needs the object back, and the rows no longer have it |
| a merge | `merge_leaf`, `merge_own`, `merge_project` | it joins its members' rows, it does not put them together |
| in the code, refused and not tried: `distinct()` of the objects, an aggregate with its own order, a fetch's config, values read after a sort or cut, a relational member's derived or dated child beside a sort | | |

The matrix's three: a sum of values that may be none (`MXC_Sliced_Equals_Union_Same2`, `MXC_Sliced_TreeKept_Union_Link1`)
and an aggregate over a chained navigation in a filter (`MXC_Slices_Equals_Union_Link1`).

## Two things for the design

1. **The rows route has one real user left: associations between Pure sets.** Of the other 391 probes 98 are now refused
   for it, 61 of which the branch answered. Nearly all go through an association (68 of the 69 in `a2`; `b`, `e`, `f` in part).
   No stress or corpus test covers these: nothing was lost there, so the probes are the only measure.
2. **The same rule fits unions with no Pure member.** With `SPIKE_ALL_UNIONS=1` every union takes it: 7 more stress tests
   answer (`CM_Union_Cut_Graph`, `CM_Union_Distinct`, five `CM_Union_*GroupBy*`), 2 are lost (`UO_Downcast`,
   `UO_DowncastTds`, a downcast over an inheritance union). It could replace the relational unions' own mechanism.

A bug `main` has too, fixed here: a union's own order column was asked of a projection that does not carry it
(`UnionSerialOrder`).

## Not checked

legend-engine's own answers for my 39 extra queries (`c2_union_more.txt`; I checked them by hand), H2, and what the SQL
costs over large tables.

The guards were run and left red, as a spike's: beside the base branch's three (`nested-json-findings.md`), the spike's two
environment switches, `NAME_COMPARE` up 2, `collectInheritanceMembers` read once more (`ShadowWalkerCensusTest`, 2 to 3),
and refusals that name no feature up 3 in the core. All are in the spike's own code; I have not tried to remove them.
