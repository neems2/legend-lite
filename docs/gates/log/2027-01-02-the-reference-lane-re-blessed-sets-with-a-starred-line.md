# 2027-01-02 — the reference lane re-blessed: sets with a starred line

Branch `claude/list-items-as-rows` (a list's items as the rows of a query, its first pull request;
`docs/designs/2027-01-01-a-lists-items-as-the-rows-of-a-query.md`). `//spec:update_reference_lane_test` moved, and
every moved line has one cause: a set mapped in Pure may have a starred line (`property*: ...`, one object for each item
of a list), where lite refused the line and the set's function did not type. Its function types now, and a set whose
line gives a property the objects of a starred set makes them in its own function, so it is refused where the starred
set is.

| line | was | now | cause |
|---|---|---|---|
| our bodies FAILED | 986 | 980 | eight names leave: five sets of `meta::pure::mapping::modelToModel::test::alloy::explosion` (`FirmEmployee` in `basicExplosionMapping`, `multipleExplosionMapping` and `mappingWithSetsUsingAndNotUsingExplosion`; `FirmEmployeeWithConstraint` in `explosionWithConstraintMapping` and `mappingWithSetsUsingAndNotUsingExplosion`) and three of `meta::pure::mapping::modelToModel::test::mft::mapping::rowexplosion` (`Person` in `rowexplosionTestMapping`, its sets `p1` and `p2` in `rowexplosionTestUnionMapping`). Two names join: `Firm` in `rowexplosionTestMapping`, whose `employees` are the objects of the starred `Person` set, which holds objects of sets with no starred line (`firm`, `address`: refused by name, a follow-up of the design); and `EquityTarget` in `meta::pure::graphFetch::tests::sourceTreeCalc::EquityTargetMapping`, whose three properties are the objects of starred sets whose lines read a list of each item of a list (`$src.payload.data.id2.FROM_Z`: refused by name) |

Neither of the two sets that join answered a query on `main`: every property the second has, and the `employees` of the
first, were refused there for the starred line. No other line moved: the count of bodies typed is of every body asked,
and no call that agreed disagrees.
