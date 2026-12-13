# legend-engine's answers: a filter after a window

Asked of legend-engine 4.145.0's own planner and executor (`tools/engine-runner`, H2 2.1.214 and DuckDB v1.3.0) on
2026-12-13, over the island's EMP table (ID, dept, salary: 1 eng 100, 2 eng 80, 3 ops NULL, 4 ops 60, 5 NULL 90,
6 eng 100). Each request is a lambda run against `test::RT`; each answer below is legend-engine's SQL and rows, as
its runner wrote them (`show_engine.py` over its JSON lines). Q1 to Q10 are the spike's; Q11 to Q15 were asked for
the edition rule's corners. Read by `register: S16`.

## H2 (engine-h2.jsonl)

```
== Q0.rows [200]
   columns: ['ID', 'dept', 'salary']
   row: [1, 'eng', 100.0]
   row: [2, 'eng', 80.0]
   row: [3, 'ops', None]
   row: [4, 'ops', 60.0]
   row: [5, None, 90.0]
   row: [6, 'eng', 100.0]
   SQL: select "emp_0"."ID" as "ID", "emp_0".dept as "dept", "emp_0".salary as "salary" from EMP as "emp_0" order by "ID" asc
== Q1.funcLag.filterSalary [200]
   columns: ['ID', 'n']
   row: [1, None]
   row: [5, None]
   row: [6, 2]
   SQL: select "subselect"."ID" as "ID", "subselect"."n" as "n" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", lag("emp_1"."ID") over (partition by "emp_1".dept order by "emp_1"."ID" asc) as "n" from EMP as "emp_1") as "subselect" where "subselect"."salary" is not null and "subselect"."salary" > cast(85.0 as float)
== Q2.aggSum.filterSalary [200]
   columns: ['ID', 's']
   row: [1, 7]
   row: [5, 5]
   row: [6, 7]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") over (partition by "emp_0".dept) as "s" from EMP as "emp_0" where "emp_0".salary is not null and "emp_0".salary > cast(85.0 as float)
== Q3.funcLag.filterPartitionCol [200]
   columns: ['ID', 'n']
   row: [1, None]
   row: [2, 1]
   row: [6, 2]
   SQL: select "subselect"."ID" as "ID", "subselect"."n" as "n" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", lag("emp_1"."ID") over (partition by "emp_1".dept order by "emp_1"."ID" asc) as "n" from EMP as "emp_1") as "subselect" where "subselect"."dept" = 'eng'
== Q4.funcRowNumber.filterSalary [200]
   columns: ['ID', 'rk']
   row: [1, 1]
   row: [5, 1]
   row: [6, 3]
   SQL: select "subselect"."ID" as "ID", "subselect"."rk" as "rk" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", row_number() over (partition by "emp_1".dept order by "emp_1"."ID" asc) as "rk" from EMP as "emp_1") as "subselect" where "subselect"."salary" is not null and "subselect"."salary" > cast(85.0 as float)
== Q5.funcArrayLag.filterSalary [200]
   columns: ['ID', 'n']
   row: [1, None]
   row: [5, None]
   row: [6, 2]
   SQL: select "subselect"."ID" as "ID", "subselect"."n" as "n" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", lag("emp_1"."ID") over (partition by "emp_1".dept order by "emp_1"."ID" asc) as "n" from EMP as "emp_1") as "subselect" where "subselect"."salary" is not null and "subselect"."salary" > cast(85.0 as float)
== Q6.aggArraySum.filterSalary [200]
   columns: ['ID', 's']
   row: [1, 9]
   row: [5, 5]
   row: [6, 9]
   SQL: select "subselect"."ID" as "ID", "subselect"."s" as "s" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", sum("emp_1"."ID") over (partition by "emp_1".dept) as "s" from EMP as "emp_1") as "subselect" where "subselect"."salary" is not null and "subselect"."salary" > cast(85.0 as float)
== Q7.funcLag.filterWindowCol [200]
   columns: ['ID', 'n']
   row: [2, 1]
   row: [4, 3]
   row: [6, 2]
   SQL: select "subselect"."ID" as "ID", "subselect"."n" as "n" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", lag("emp_1"."ID") over (partition by "emp_1".dept order by "emp_1"."ID" asc) as "n" from EMP as "emp_1") as "subselect" where "subselect"."n" is not null
== Q8.aggNoOver.filterSalary [200]
   columns: ['ID', 's']
   row: [1, 21]
   row: [5, 21]
   row: [6, 21]
   SQL: select "subselect"."ID" as "ID", "subselect"."s" as "s" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", sum("emp_1"."ID") over () as "s" from EMP as "emp_1") as "subselect" where "subselect"."salary" is not null and "subselect"."salary" > cast(85.0 as float)
== Q9.aggSumOrdered.filterSalary [200]
   columns: ['ID', 's']
   row: [1, 1]
   row: [5, 5]
   row: [6, 7]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") over (partition by "emp_0".dept order by "emp_0"."ID" asc) as "s" from EMP as "emp_0" where "emp_0".salary is not null and "emp_0".salary > cast(85.0 as float)
== Q10.funcLag.filterSalary.thenSort [200]
   columns: ['ID', 'n']
   row: [1, None]
   row: [5, None]
   row: [6, 2]
   SQL: select "subselect"."ID" as "ID", "subselect"."n" as "n" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", lag("emp_1"."ID") over (partition by "emp_1".dept order by "emp_1"."ID" asc) as "n" from EMP as "emp_1") as "subselect" where "subselect"."salary" is not null and "subselect"."salary" > cast(85.0 as float) order by "ID" asc
```

## H2 (engine2-h2.jsonl)

```
== Q11.aggSum.filterWindowCol [200]
   columns: ['ID', 's']
   row: [1, 9]
   row: [2, 9]
   row: [3, 7]
   row: [4, 7]
   row: [6, 9]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") over (partition by "emp_0".dept) as "s" from EMP as "emp_0" qualify sum("emp_0"."ID") over (partition by "emp_0".dept) > 5
== Q12.aggSum.thenExtend.filterSalary [200]
   columns: ['ID', 's']
   row: [1, 7]
   row: [5, 5]
   row: [6, 7]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") over (partition by "emp_0".dept) as "s" from EMP as "emp_0" where "emp_0".salary is not null and "emp_0".salary > cast(85.0 as float)
== Q13.aggSum.twice.filterSalary [500]
    {'code': -1, 'message': 'JdbcSQLSyntaxErrorException: Column "emp_0.ID" must be in the GROUP BY list; SQL statement:\n-- "executionTraceID" : "655155e6-4f68-4ca8-b676-d31b563efef7"\nselect "emp_0"."ID" as "ID", sum("emp_0"."ID") over (partition by "emp_0".dept) as "s", count("emp_0"."ID") as "t" from EMP as "emp_0" where "emp [90016-214]', 'status': 'error', 'trace': ...
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") over (partition by "emp_0".dept) as "s", count("emp_0"."ID") as "t" from EMP as "emp_0" where "emp_0".salary is not null and "emp_0".salary > cast(85.0 as float)
== Q14.aggSum.thenSelect.filterSalary [200]
   columns: ['ID', 's']
   row: [1, 7]
   row: [5, 5]
   row: [6, 7]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") over (partition by "emp_0".dept) as "s" from EMP as "emp_0" where "emp_0".salary is not null and "emp_0".salary > cast(85.0 as float)
== Q15.aggSum.filterPartition [200]
   columns: ['ID', 's']
   row: [1, 9]
   row: [2, 9]
   row: [6, 9]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") over (partition by "emp_0".dept) as "s" from EMP as "emp_0" where "emp_0".dept = 'eng'
```

## DuckDB (engine-duckdb.jsonl)

```
== Q0.rows [200]
   columns: ['ID', 'dept', 'salary']
   row: [1, 'eng', 100.0]
   row: [2, 'eng', 80.0]
   row: [3, 'ops', None]
   row: [4, 'ops', 60.0]
   row: [5, None, 90.0]
   row: [6, 'eng', 100.0]
   SQL: select "emp_0"."ID" as "ID", "emp_0".dept as "dept", "emp_0".salary as "salary" from EMP as "emp_0" order by "ID"
== Q1.funcLag.filterSalary [200]
   columns: ['ID', 'n']
   row: [1, None]
   row: [6, 2]
   row: [5, None]
   SQL: select "subselect"."ID" as "ID", "subselect"."n" as "n" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", lag("emp_1"."ID") OVER (Partition By "emp_1".dept Order By "emp_1"."ID" asc) as "n" from EMP as "emp_1") as "subselect" where ("subselect"."salary" is not null and "subselect"."salary" > 85.0)
== Q2.aggSum.filterSalary [200]
   columns: ['ID', 's']
   row: [1, 7]
   row: [6, 7]
   row: [5, 5]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") OVER (Partition By "emp_0".dept) as "s" from EMP as "emp_0" where ("emp_0".salary is not null and "emp_0".salary > 85.0)
== Q3.funcLag.filterPartitionCol [200]
   columns: ['ID', 'n']
   row: [1, None]
   row: [2, 1]
   row: [6, 2]
   SQL: select "subselect"."ID" as "ID", "subselect"."n" as "n" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", lag("emp_1"."ID") OVER (Partition By "emp_1".dept Order By "emp_1"."ID" asc) as "n" from EMP as "emp_1") as "subselect" where "subselect"."dept" = 'eng'
== Q4.funcRowNumber.filterSalary [200]
   columns: ['ID', 'rk']
   row: [1, 1]
   row: [6, 3]
   row: [5, 1]
   SQL: select "subselect"."ID" as "ID", "subselect"."rk" as "rk" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", row_number() OVER (Partition By "emp_1".dept Order By "emp_1"."ID" asc) as "rk" from EMP as "emp_1") as "subselect" where ("subselect"."salary" is not null and "subselect"."salary" > 85.0)
== Q5.funcArrayLag.filterSalary [200]
   columns: ['ID', 'n']
   row: [5, None]
   row: [1, None]
   row: [6, 2]
   SQL: select "subselect"."ID" as "ID", "subselect"."n" as "n" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", lag("emp_1"."ID") OVER (Partition By "emp_1".dept Order By "emp_1"."ID" asc) as "n" from EMP as "emp_1") as "subselect" where ("subselect"."salary" is not null and "subselect"."salary" > 85.0)
== Q6.aggArraySum.filterSalary [200]
   columns: ['ID', 's']
   row: [1, 9]
   row: [6, 9]
   row: [5, 5]
   SQL: select "subselect"."ID" as "ID", "subselect"."s" as "s" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", sum("emp_1"."ID") OVER (Partition By "emp_1".dept) as "s" from EMP as "emp_1") as "subselect" where ("subselect"."salary" is not null and "subselect"."salary" > 85.0)
== Q7.funcLag.filterWindowCol [200]
   columns: ['ID', 'n']
   row: [4, 3]
   row: [2, 1]
   row: [6, 2]
   SQL: select "subselect"."ID" as "ID", "subselect"."n" as "n" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", lag("emp_1"."ID") OVER (Partition By "emp_1".dept Order By "emp_1"."ID" asc) as "n" from EMP as "emp_1") as "subselect" where "subselect"."n" is not null
== Q8.aggNoOver.filterSalary [200]
   columns: ['ID', 's']
   row: [1, 21]
   row: [5, 21]
   row: [6, 21]
   SQL: select "subselect"."ID" as "ID", "subselect"."s" as "s" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", sum("emp_1"."ID") OVER () as "s" from EMP as "emp_1") as "subselect" where ("subselect"."salary" is not null and "subselect"."salary" > 85.0)
== Q9.aggSumOrdered.filterSalary [200]
   columns: ['ID', 's']
   row: [5, 5]
   row: [1, 1]
   row: [6, 7]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") OVER (Partition By "emp_0".dept Order By "emp_0"."ID" asc) as "s" from EMP as "emp_0" where ("emp_0".salary is not null and "emp_0".salary > 85.0)
== Q10.funcLag.filterSalary.thenSort [200]
   columns: ['ID', 'n']
   row: [1, None]
   row: [5, None]
   row: [6, 2]
   SQL: select "subselect"."ID" as "ID", "subselect"."n" as "n" from (select "emp_1"."ID" as "ID", "emp_1"."firstName" as "firstName", "emp_1"."LAST_NAME" as "LAST_NAME", "emp_1".dept as "dept", "emp_1".salary as "salary", "emp_1".bonus as "bonus", "emp_1".age as "age", "emp_1".hired as "hired", lag("emp_1"."ID") OVER (Partition By "emp_1".dept Order By "emp_1"."ID" asc) as "n" from EMP as "emp_1") as "subselect" where ("subselect"."salary" is not null and "subselect"."salary" > 85.0) order by "ID"
```

## DuckDB (engine2-duckdb.jsonl)

```
== Q11.aggSum.filterWindowCol [200]
   columns: ['ID', 's']
   row: [3, 7]
   row: [4, 7]
   row: [1, 9]
   row: [2, 9]
   row: [6, 9]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") OVER (Partition By "emp_0".dept) as "s" from EMP as "emp_0" qualify sum("emp_0"."ID") OVER (Partition By "emp_0".dept) > 5
== Q12.aggSum.thenExtend.filterSalary [200]
   columns: ['ID', 's']
   row: [1, 7]
   row: [6, 7]
   row: [5, 5]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") OVER (Partition By "emp_0".dept) as "s" from EMP as "emp_0" where ("emp_0".salary is not null and "emp_0".salary > 85.0)
== Q13.aggSum.twice.filterSalary [500]
    {'code': -1, 'message': 'SQLException: Binder Error: column "ID" must appear in the GROUP BY clause or must be part of an aggregate function.\nEither add it to the GROUP BY list, or use "ANY_VALUE(ID)" if the exact value of "ID" is not important.\n\nLINE 2: select "emp_0"."ID" as "ID", sum("emp_0"."ID") OVER (Partition...\n               ^', 'status': 'error', 'trace': ...
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") OVER (Partition By "emp_0".dept) as "s", count("emp_0"."ID") as "t" from EMP as "emp_0" where ("emp_0".salary is not null and "emp_0".salary > 85.0)
== Q14.aggSum.thenSelect.filterSalary [200]
   columns: ['ID', 's']
   row: [1, 7]
   row: [6, 7]
   row: [5, 5]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") OVER (Partition By "emp_0".dept) as "s" from EMP as "emp_0" where ("emp_0".salary is not null and "emp_0".salary > 85.0)
== Q15.aggSum.filterPartition [200]
   columns: ['ID', 's']
   row: [1, 9]
   row: [2, 9]
   row: [6, 9]
   SQL: select "emp_0"."ID" as "ID", sum("emp_0"."ID") OVER (Partition By "emp_0".dept) as "s" from EMP as "emp_0" where "emp_0".dept = 'eng'
```

## The requests

```
Q0.rows	|#>{store::HR.EMP}#->select(~[ID, dept, salary])->sort(~ID->ascending())->from(test::RT)
Q1.funcLag.filterSalary	|#>{store::HR.EMP}#->extend(over(~dept, ~ID->ascending()), ~n:{p,w,r|$p->lag($r).ID})->filter(x|$x.salary > 85.0)->select(~[ID, n])->from(test::RT)
Q2.aggSum.filterSalary	|#>{store::HR.EMP}#->extend(over(~dept), ~s:{p,w,r|$r.ID}:y|$y->plus())->filter(x|$x.salary > 85.0)->select(~[ID, s])->from(test::RT)
Q3.funcLag.filterPartitionCol	|#>{store::HR.EMP}#->extend(over(~dept, ~ID->ascending()), ~n:{p,w,r|$p->lag($r).ID})->filter(x|$x.dept == 'eng')->select(~[ID, n])->from(test::RT)
Q4.funcRowNumber.filterSalary	|#>{store::HR.EMP}#->extend(over(~dept, ~ID->ascending()), ~rk:{p,w,r|$p->rowNumber($r)})->filter(x|$x.salary > 85.0)->select(~[ID, rk])->from(test::RT)
Q5.funcArrayLag.filterSalary	|#>{store::HR.EMP}#->extend(over(~dept, ~ID->ascending()), ~[n:{p,w,r|$p->lag($r).ID}])->filter(x|$x.salary > 85.0)->select(~[ID, n])->from(test::RT)
Q6.aggArraySum.filterSalary	|#>{store::HR.EMP}#->extend(over(~dept), ~[s:{p,w,r|$r.ID}:y|$y->plus()])->filter(x|$x.salary > 85.0)->select(~[ID, s])->from(test::RT)
Q7.funcLag.filterWindowCol	|#>{store::HR.EMP}#->extend(over(~dept, ~ID->ascending()), ~n:{p,w,r|$p->lag($r).ID})->filter(x|$x.n->isNotEmpty())->select(~[ID, n])->from(test::RT)
Q8.aggNoOver.filterSalary	|#>{store::HR.EMP}#->extend(~s:{r|$r.ID}:y|$y->plus())->filter(x|$x.salary > 85.0)->select(~[ID, s])->from(test::RT)
Q9.aggSumOrdered.filterSalary	|#>{store::HR.EMP}#->extend(over(~dept, ~ID->ascending()), ~s:{p,w,r|$r.ID}:y|$y->plus())->filter(x|$x.salary > 85.0)->select(~[ID, s])->from(test::RT)
Q10.funcLag.filterSalary.thenSort	|#>{store::HR.EMP}#->extend(over(~dept, ~ID->ascending()), ~n:{p,w,r|$p->lag($r).ID})->filter(x|$x.salary > 85.0)->select(~[ID, n])->sort(~ID->ascending())->from(test::RT)
Q11.aggSum.filterWindowCol	|#>{store::HR.EMP}#->extend(over(~dept), ~s:{p,w,r|$r.ID}:y|$y->plus())->filter(x|$x.s > 5)->select(~[ID, s])->from(test::RT)
Q12.aggSum.thenExtend.filterSalary	|#>{store::HR.EMP}#->extend(over(~dept), ~s:{p,w,r|$r.ID}:y|$y->plus())->extend(~d:x|$x.ID * 2)->filter(x|$x.salary > 85.0)->select(~[ID, s])->from(test::RT)
Q13.aggSum.twice.filterSalary	|#>{store::HR.EMP}#->extend(over(~dept), ~s:{p,w,r|$r.ID}:y|$y->plus())->extend(over(~dept), ~t:{p,w,r|$r.ID}:y|$y->count())->filter(x|$x.salary > 85.0)->select(~[ID, s, t])->from(test::RT)
Q14.aggSum.thenSelect.filterSalary	|#>{store::HR.EMP}#->extend(over(~dept), ~s:{p,w,r|$r.ID}:y|$y->plus())->select(~[ID, salary, s])->filter(x|$x.salary > 85.0)->select(~[ID, s])->from(test::RT)
Q15.aggSum.filterPartition	|#>{store::HR.EMP}#->extend(over(~dept), ~s:{p,w,r|$r.ID}:y|$y->plus())->filter(x|$x.dept == 'eng')->select(~[ID, s])->from(test::RT)
```
