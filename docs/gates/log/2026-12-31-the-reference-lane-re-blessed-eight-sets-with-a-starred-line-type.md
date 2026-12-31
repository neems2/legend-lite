# 2026-12-31 — the reference lane re-blessed: eight sets with a starred line type

Branch `claude/one-object-for-each-item` (PR #791). `//spec:update_reference_lane_test` moved, and every moved line has
one cause: a set mapped in Pure may have a starred line (`property*: ...`, one object for each item of a list), where
lite refused the line and the set's function did not type. Eight sets of legend-engine's own test mappings have one,
and each function types now.

| line | was | now | cause |
|---|---|---|---|
| our bodies FAILED | 986 | 978 | five sets of `meta::pure::mapping::modelToModel::test::alloy::explosion` (`FirmEmployee` in `basicExplosionMapping`, `multipleExplosionMapping` and `mappingWithSetsUsingAndNotUsingExplosion`; `FirmEmployeeWithConstraint` in `explosionWithConstraintMapping` and `mappingWithSetsUsingAndNotUsingExplosion`) and three of `meta::pure::mapping::modelToModel::test::mft::mapping::rowexplosion` (`Person` in `rowexplosionTestMapping`, its sets `p1` and `p2` in `rowexplosionTestUnionMapping`) |

The eight names leave the list of failed bodies. No other line moved: the count of bodies typed is of every body
asked, and no call that agreed disagrees.
