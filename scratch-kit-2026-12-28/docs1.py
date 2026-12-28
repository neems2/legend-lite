def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('docs/register/S1.md',[
(" (until then the ruling of 2026-09-22 made it fail the build; register `views-by-edition`) |",
 " (until then the ruling of 2026-09-22 made it fail the build; register `views-by-edition`). **Amended 2026-12-27**: such a gap in one line of a class's set (a function legend-engine's mappings have and lite does not write yet, `chr` for one, in the line or in the condition of a join it takes; a shape of line lite does not write) refuses that line's property alone, where a query reads it, naming the gap: the class's other properties answer, in a union too. A gap in what makes the set's rows (its filter, its grouping, its main table, what `~distinct` tells them apart by) refuses the class as before, and a union the set is a member of and a link to it, each where a query needs them. Nothing answers in a refused line's or set's place: not another set of the class, not another mapping of the runtime, not another join, line or association mapping of the same property's name |"),
(' and 2026-12-20 ("Okay", to the table by edition) |',
 ' and 2026-12-20 ("Okay", to the table by edition). The amendment for a line: the user, 2026-12-27 ("Yes", to "when a line is correct but lite doesn\'t support it yet, refuse only the queries that read that property, instead of every query on the class?"; `docs/designs/2026-12-23-mapping-compile.md`, amended that day) |'),
("for views, `ViewsByEditionTest` |",
 "for views, `ViewsByEditionTest`; for a line, `RefusalInvariantTest` (every kind of set, each part broken, every query) and the worked answers `mapped-unsupported` |"),
])
sub('docs/register/relational-mapping-type-at-compile.md',[
("a union reads each member's every property (never an answer with the member's value missing; posted with it, and accepted with it).",
 "a union reads each member's every property (never an answer with the member's value missing; posted with it, and accepted with it). A line that is no mistake but that lite does not write yet, in its formula or in the condition of a join it takes (`chr`, which legend-engine's mappings have), refuses its property alone, in a union too (2026-12-27, register `S1`)."),
])
sub('docs/DIFFERENCES_FROM_LEGEND_ENGINE.md',[
("  refuses a column of another table for every query on it.\n",
 "  refuses a column of another table for every query on it.\n"
 "- **A line lite does not support yet** (a function legend-engine's mappings have and lite does not, `chr` for one, in\n"
 "  the line or in the condition of a join it takes) is no mistake: no compile fails on it, and a query is refused, with\n"
 "  the reason, only where it reads the line's property, in a union too (ruled 2026-12-27, register `S1`). In what makes\n"
 "  a class mapping's rows (its filter, its grouping, its main table, what `~distinct` tells them apart by) it refuses\n"
 "  every query on the class.\n"),
])
sub('docs/designs/2026-12-23-mapping-compile.md',[
("What lite cannot write of a set's rows, its filter, its grouping or its main\ntable, still refuses every query on the class, for the same reason as before. A compile is as it was: a mistake fails lite's\nedition, and lite's own gap fails none (`docs/decisions/check-what-is-asked.md`).",
 "What lite cannot write of a set's rows, its filter, its grouping, its main\ntable or what `~distinct` tells them apart by, still refuses every query on the class, for the same reason as before. A\ncompile is as it was: a mistake fails lite's edition, and lite's own gap fails none (`docs/decisions/check-what-is-asked.md`)."),
("**Why.** It is that ruling's own measure:",
 "**What came with it when it was built:**\n\n"
 "- *A mistake beside a gap is seen.* Nothing of a set with a gap was typed, so a mistake in another of its lines was\n"
 "  reported by no compile. It is now, as in a set without a gap.\n"
 "- *Lite's own gap failed a compile, and does no more.* A union or an inheritance one of whose sets lite cannot write, and a\n"
 "  class with a link to it, failed lite's compile check: they call that set's function, which was not declared. It is\n"
 "  declared now, with the gap for a body, so what names the set compiles, and a query that needs the set's rows is refused\n"
 "  with the reason.\n"
 "- *Nothing answers in the place of what is refused:* not another set of the class, not another mapping of the runtime, not\n"
 "  another line, join or association mapping of the same property's name. Where one did, with rows that are not the\n"
 "  mapping's, the query is refused.\n"
 "- *In a union* a line lite does not support refuses its property alone too. A mistake in a member's line, and a function\n"
 "  nothing defines, still refuse every query on the union.\n"
 "- *A property with several lines in one set* is refused if lite cannot write one of them: the others are not its rows.\n\n"
 "**Why.** It is that ruling's own measure:"),
])
