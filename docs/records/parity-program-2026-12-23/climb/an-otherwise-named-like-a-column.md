# An `Otherwise` whose property is named like a column

**What named it.** The review of the `~distinct` register rows: `firm ( ... ) Otherwise([f]: @PF)` over a table with a column
`FIRM` was refused by every query that reads `firm`, "relation has no column 'firm'". legend-engine 4.145.0 answers.

**What was wrong.** A class-typed property's join is a slot of the set's row, named after the property. Where the table has a
column of that name, in any case, the slot takes another (`firm_nav`). A plain join's line reads the name the slot took; an
`Otherwise`'s read the property's.

**What changed.** The `Otherwise` reads its slot by the name it took (`JoinChainEmission.navSlotFor`), as the plain join does.
Two things that rested on the property's bare name go with it:

- A slot is its owning class's property's. `detail ( firm: @PO )` beside `firm ( ... ) Otherwise([f]: @PF)` shared one slot,
  so the second line written answered the first one's join: a wrong answer on `main`, where no column hid it.
- A set inlined from an included mapping has its joins written, as its lines are read. They were looked for in the mapping's
  own sets alone.

**Tests.** `OtherwiseNamedLikeAColumnTest`: a property of the class and an association's, each projected from the embedded line
and from the join, filtered by both, and fetched; beside an embedded mapping's join of the same name, in both orders; and
inlined from an included mapping.
