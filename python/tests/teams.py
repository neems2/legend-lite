"""Teams that use each other's data (docs/designs/2026-12-29-teams-use-each-others-models.md), the same on every database: the
desk loads trades and prices and publishes a product, a class on it and a data space that names the product; RISK joins
its own limits to the desk's class and asks on its own deployment; FINANCE deploys nothing and asks too. Every number is
worked out by hand."""

import datetime
import json
import tempfile
import threading
import unittest
from collections.abc import Mapping
from decimal import Decimal
from pathlib import Path
from types import MappingProxyType
from typing import Any

import legend_lite as ll

TRADES = "ID,SYMBOL,QTY\nt1,AAPL,100\nt2,AAPL,-30\nt3,MSFT,50\nt4,TSLA,10\n"
PRICES = "SYM,PX\nAAPL,200.5\nMSFT,400\nTSLA,10\n"
LIMITS = "SYM,MOST\nAAPL,10000\nMSFT,25000\n"
# AAPL 100 - 30 = 70 at 200.5, MSFT 50 at 400, TSLA 10 at 10; TSLA has no limit
WORTH = {"AAPL": Decimal(14035), "MSFT": Decimal(20000), "TSLA": Decimal(100)}
MOST = {"AAPL": Decimal(10000), "MSFT": Decimal(25000), "TSLA": None}

# {o}: the packages' own prefix; {c}: the database, as a connection says it; {d}, {r}: the schemas of the teams' tables
MODEL = """
###Lakehouse
Ingest {o}desk::Trades Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned datasetGroup={d}
[ TRADE( ID: Varchar(20)[1], SYMBOL: Varchar(12)[1], QTY: BigInt[1] ) pk=[ ID ]; ]
Ingest {o}desk::Prices Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned datasetGroup={d}
[ PRICE( SYM: Varchar(12)[1], PX: Decimal(18,4)[1] ) pk=[ SYM ]; ]
Deployment {o}desk::On {{ deploys: [ {o}desk::Trades, {o}desk::Prices, {o}desk::Book ]; history: {o}desk::Db; }}

Ingest {o}risk::Limits Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned datasetGroup={r}
[ LIMIT_OF( SYM: Varchar(12)[1], MOST: Decimal(18,2)[1] ) pk=[ SYM ]; ]
Ingest {o}risk::Kept datasetGroup={r}
[
  WORTH( |#P{{{o}desk::Book.positions}}#->select(~[SYMBOL, VALUE]) ) pk=[ SYMBOL ] writeMode=BatchMilestoned;
  HELD( |#I{{{o}risk::Kept.WORTH}}#->latest()->join(#P{{{o}desk::Book.positions}}#->select(~[SYMBOL, QTY])->rename(~SYMBOL, ~S),
    JoinKind.INNER, {{w, p|$w.SYMBOL == $p.S}})->select(~[SYMBOL, VALUE, QTY]) ) pk=[ SYMBOL ] writeMode=BatchMilestoned;
]
Deployment {o}risk::On {{ deploys: [ {o}risk::Limits, {o}risk::Product ]; history: {o}risk::Db; }}
Deployment {o}risk::Shares {{ deploys: [ {o}risk::Kept, {o}risk::Over ]; history: {o}risk::Db; }}

Deployment {o}fin::On {{ deploys: [ ]; history: {o}fin::Db; }}
Deployment {o}fin::Shares {{ deploys: [ {o}fin::Seen ]; history: {o}fin::Db; }}

###DataProduct
DataProduct {o}desk::Book
{{
  title: 'Book'
  accessPoints: [
    model ('Its classes') Model {{ mapping: {o}desk::Held; }} [ ],
    tables ('Its tables') [
      positions ('What is held of each symbol'): LH(|#I{{{o}desk::Trades.TRADE}}#->latest()
        ->groupBy(~[SYMBOL], ~[QTY: t|$t.QTY : y|$y->sum()])
        ->join(#I{{{o}desk::Prices.PRICE}}#->latest(), JoinKind.INNER, {{a, b|$a.SYMBOL == $b.SYM}})
        ->extend(~[VALUE: r|$r.QTY * $r.PX])->select(~[SYMBOL, QTY, VALUE])),
      trades_of ('The trades of one symbol'): LH(symbol: String[1]|#I{{{o}desk::Trades.TRADE}}#->latest()
        ->filter(t|$t.SYMBOL == $symbol)->select(~[ID, SYMBOL, QTY])),
      known ('The trades known now, by their class'): LH(|{o}desk::Trade.all(%latest)
        ->project(~[ID: t|$t.id, QTY: t|$t.qty])->withMapping({o}desk::Loaded))
    ]
  ]
}}
DataProduct {o}risk::Product
{{
  title: 'Limits'
  accessPoints: [
    model ('Its classes') Model {{ mapping: {o}risk::Limited; }} [ ],
    tables ('Its tables') [ limits ('The limits'): LH(|#I{{{o}risk::Limits.LIMIT_OF}}#->latest()->select(~[SYM, MOST])) ]
  ]
}}
DataProduct {o}risk::Over
{{
  accessPoints: [
    tables ('Its tables') [
      worth: LH(|#P{{{o}desk::Book.positions}}#->select(~[SYMBOL, VALUE])),
      kept: LH(|#I{{{o}risk::Kept.HELD}}#->latest()->select(~[SYMBOL, VALUE, QTY])),
      counted: LH(|#P{{{o}desk::Book.positions}}#->extend(~[N: p|{o}risk::trades($p.SYMBOL)])->select(~[SYMBOL, N]))
    ]
  ]
}}
DataProduct {o}fin::Seen
{{
  accessPoints: [
    tables ('Its tables') [
      worth: LH(|#P{{{o}risk::Over.worth}}#->select(~[SYMBOL])),
      kept: LH(|#P{{{o}risk::Over.kept}}#->select(~[SYMBOL]))
    ]
  ]
}}

###DataSpace
DataSpace {o}desk::Positions
{{
  executionContexts: [ {{ name: 'model'; mappingProvider: {o}desk::Book.model; }} ];
  defaultExecutionContext: 'model';
}}
DataSpace {o}risk::Space
{{
  executionContexts: [ {{ name: 'model'; mappingProvider: {o}risk::Product.model; }} ];
  defaultExecutionContext: 'model';
}}

###Pure
Class {o}desk::Position {{ symbol: String[1]; qty: Integer[1]; value: Decimal[1]; }}
Class <<temporal.processingtemporal>> {o}desk::Trade {{ id: String[1]; qty: Integer[1]; }}
Class <<temporal.processingtemporal>> {o}desk::Shown {{ id: String[1]; qty: Integer[1]; }}
Class {o}risk::Limit {{ symbol: String[1]; most: Decimal[1]; }}
Association {o}risk::Position_Limit {{ position: {o}desk::Position[0..1]; limit: {o}risk::Limit[0..1]; }}
Association {o}fin::Position_Limit {{ held: {o}desk::Position[0..1]; allowed: {o}risk::Limit[0..1]; }}
function {o}desk::positions(): meta::pure::metamodel::relation::Relation<Any>[1] {{ #P{{{o}desk::Book.positions}}# }}
function {o}desk::loaded(): meta::pure::metamodel::relation::Relation<Any>[1] {{ #I{{{o}desk::Trades.TRADE}}# }}
function {o}desk::known(): meta::pure::metamodel::relation::Relation<Any>[1] {{ #P{{{o}desk::Book.known}}# }}
function {o}risk::trades(of: String[1]): Integer[1] {{ #P{{{o}desk::Book.trades_of($of)}}#->size() }}
function {o}risk::limits(): meta::pure::metamodel::relation::Relation<Any>[1] {{ #P{{{o}risk::Product.limits}}# }}

###Mapping
Mapping {o}desk::Held
(
  *{o}desk::Position: Relation {{ ~func {o}desk::positions():Relation<Any>[1] symbol: SYMBOL, qty: QTY, value: VALUE }}
)
Mapping {o}desk::Loaded ( *{o}desk::Trade: Relation {{ ~func {o}desk::loaded():Relation<Any>[1] id: ID, qty: QTY }} )
Mapping {o}desk::Known ( *{o}desk::Shown: Relation {{ ~func {o}desk::known():Relation<Any>[1] id: ID, qty: QTY }} )
Mapping {o}risk::Limited ( *{o}risk::Limit: Relation {{ ~func {o}risk::limits():Relation<Any>[1] symbol: SYM, most: MOST }} )
Mapping {o}risk::Joined
(
  include dataspace {o}desk::Positions
  include mapping {o}risk::Limited
  {o}risk::Position_Limit: ModelJoin
  {{
    {{position: {o}desk::Position[1], limit: {o}risk::Limit[1]|$position.symbol == $limit.symbol}}
  }}
)
Mapping {o}fin::Joined
(
  include dataspace {o}desk::Positions
  include dataspace {o}risk::Space
  {o}fin::Position_Limit: ModelJoin
  {{
    {{held: {o}desk::Position[1], allowed: {o}risk::Limit[1]|$held.symbol == $allowed.symbol}}
  }}
)

###Relational
Database {o}desk::DB ( )

###Connection
RelationalDatabaseConnection {o}desk::Db {{ store: {o}desk::DB; {c} }}
RelationalDatabaseConnection {o}risk::Db {{ store: {o}desk::DB; {c} }}
RelationalDatabaseConnection {o}fin::Db {{ store: {o}desk::DB; {c} }}
"""

# one team of a round of three, each of which has its neighbour's product in its model and knows no further
ONE = """
###Lakehouse
Ingest {o}{t}::Feed Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned datasetGroup={g}
[ {n}_ROWS( ID: Varchar(20)[1] ) pk=[ ID ]; ]
Ingest {o}{t}::Views datasetGroup={g}
[ {n}_KEPT( |{of}->select(~[ID]) ) pk=[ ID ] writeMode=BatchMilestoned; ]
Deployment {o}{t}::Round {{ deploys: [ {o}{t}::Feed, {o}{t}::Views, {o}{t}::Out ]; history: {o}{t}::Db; }}
###DataProduct
DataProduct {o}{t}::Out
{{ accessPoints: [ tables ('Its tables') [ held: LH(|#I{{{o}{t}::Views.{n}_KEPT}}#->latest()->select(~[ID])) ] ] }}
###Relational
Database {o}{t}::DB ( )
###Connection
RelationalDatabaseConnection {o}{t}::Db {{ store: {o}{t}::DB; {c} }}
"""

# RISK's own text, beside what the desk published: nothing of the desk's is in it
RISK = """
###Lakehouse
Ingest {o}risk::Limits Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned datasetGroup={r}
[ LIMIT_OF( SYM: Varchar(12)[1], MOST: Decimal(18,2)[1] ) pk=[ SYM ]; ]
Deployment {o}risk::On {{ deploys: [ {o}risk::Limits, {o}risk::Bare ]; history: {o}risk::Db; }}

###DataProduct
DataProduct {o}risk::Bare
{{ accessPoints: [ limits ('What may be held'): LH(|#I{{{o}risk::Limits.LIMIT_OF}}#->latest()->select(~[SYM, MOST])) ] }}

###Pure
Class {o}risk::Limit {{ symbol: String[1]; most: Decimal[1]; }}
Association {o}risk::Position_Limit {{ position: {o}desk::Position[0..1]; limit: {o}risk::Limit[0..1]; }}
function {o}risk::limits(): meta::pure::metamodel::relation::Relation<Any>[1] {{ #I{{{o}risk::Limits.LIMIT_OF}}#->latest() }}

###Mapping
Mapping {o}risk::Limited ( *{o}risk::Limit: Relation {{ ~func {o}risk::limits():Relation<Any>[1] symbol: SYM, most: MOST }} )
Mapping {o}risk::Joined
(
  include dataspace {o}desk::Positions
  include mapping {o}risk::Limited
  {o}risk::Position_Limit: ModelJoin
  {{
    {{position: {o}desk::Position[1], limit: {o}risk::Limit[1]|$position.symbol == $limit.symbol}}
  }}
)

###Relational
Database {o}risk::DB ( )

###Connection
RelationalDatabaseConnection {o}risk::Db {{ store: {o}risk::DB; {c} }}
"""


# one of two teams that read each other, with nothing in a circle: its views, and its access points
MONDAY, TUESDAY = ({"attributes": {"businessDate": f"2026-11-{day}"}} for day in (23, 24))

OF_TWO = """
###Lakehouse
Ingest {o}{t}::Feed Snapshot<CSV(parseHeader=true, quoteCharacter='"')> {says}writeMode=BatchMilestoned datasetGroup={g}
[ {n}_ROWS( ID: Varchar(20)[1] ) pk=[ ID ]; ]
Ingest {o}{t}::Views {follows}{barrier}datasetGroup={g} [ {views} ]
Deployment {o}{t}::Round {{ deploys: [ {o}{t}::Feed, {o}{t}::Views, {o}{t}::Out ]; history: {o}{t}::Db; }}
###DataProduct
DataProduct {o}{t}::Out {{ accessPoints: [ tables ('Its tables') [ {points} ] ] }}
###Relational
Database {o}{t}::DB ( )
###Connection
RelationalDatabaseConnection {o}{t}::Db {{ store: {o}{t}::DB; {c} }}
"""


class Teams(unittest.TestCase):
    """The story. A database says how each team signs in (``session``) and how one gives another its product (``give``)."""

    own = ""
    schemas: Mapping[str, str] = MappingProxyType({"d": "desk_tables", "r": "risk_tables", "f": "fin_tables"})
    # whether a database has accounts, so that a team given nothing is refused
    accounts = True
    # the bytes of a name that it keeps, where that is few
    longest: int | None = None

    def setUp(self):
        folder = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        self.addCleanup(folder.cleanup)
        self.folder = Path(folder.name)
        self.files = 0

    def connection(self):
        """The database, as a model's connection says one."""
        raise NotImplementedError

    def session(self, team) -> dict[str, Any]:
        """How ``team`` runs a command and a query: the arguments that say so."""
        raise NotImplementedError

    def give(self, team, product, views, functions, to):
        """``team`` gives ``to`` its deployed ``product``: these views and functions of it, and nothing else."""
        raise NotImplementedError

    def model(self, *edits, of=MODEL):
        text = of.format(o=self.own, c=self.connection(), **self.schemas)
        for before, after in edits:
            self.assertIn(before, text)
            text = text.replace(before, after)
        return text

    def deploy(self, team, model=None, deployment="On"):
        return ll.deploy(model or self.model(), f"{self.own}{team}::{deployment}", **self.session(team))

    def load(self, team, ingest, dataset, rows, model=None):
        self.files += 1
        path = self.folder / f"{dataset}{self.files}.csv"
        path.write_text(rows, encoding="utf-8")
        return ll.load(
            model or self.model(),
            f"{self.own}{team}::On",
            f"{self.own}{team}::{ingest}",
            {dataset: path},
            **self.session(team),
        )

    def refresh(self, model=None, **more):
        """RISK's refresh of what it keeps: whether each view had landed already, and what it says it read."""
        kept = f"{self.own}risk::Kept"
        rows = ll.refresh(model or self.model(), f"{self.own}risk::Shares", kept, **{**self.session("risk"), **more})
        return {row["dataset"]: (row["already_landed"], row["read"]) for row in rows}

    def sql(self, team, statement):
        """The rows of a statement of ``team``'s own."""
        raise NotImplementedError

    def refreshed(self, team, product):
        """The number and the digest of each access point of ``product``, as whoever may use it reads them."""
        schema = (self.own + product).replace("::", "__")
        rows = self.sql(team, f"SELECT access_point, number, digest FROM {schema}.refreshed")
        return {str(point).rpartition(".")[2]: (int(number), digest) for point, number, digest in rows}

    def behind(self, team, product):
        """What each access point of ``product`` reads of other teams: whether itself, and the number it did."""
        schema = (self.own + product).replace("::", "__")
        rows = self.sql(team, f"SELECT DISTINCT access_point, reads, direct, number FROM {schema}.refreshed_from")
        said = {
            (str(a).rpartition(".")[2], str(r).removeprefix(self.own)): (d, n if n is None else int(n))
            for a, r, d, n in rows
        }
        self.assertEqual(len(said), len(rows), rows)
        return said

    def ask(self, team, query, params=None, model=None, on=None, dependencies=()):
        """The rows of ``query``, where ``@`` stands for the packages' prefix, on ``team``'s own deployment."""
        return self.rows(team, query, model, f"{self.own}{on or team}::On", params, dependencies=dependencies)

    def rows(self, team, query, model=None, *place, dependencies=()):
        """The rows of ``query``, asked by ``team`` where ``place`` says, or naming none."""
        asked, text = query.replace("@", self.own), self.model() if model is None else model
        rows = ll.run_query(text, asked, *place, dependencies=dependencies, **self.session(team))
        return [tuple(row.values()) for row in rows]

    def refused(self, words, call, *given, **named):
        with self.assertRaises(Exception) as said:
            call(*given, **named)
        for each in words:
            self.assertIn(each.replace("@", self.own).lower(), str(said.exception).lower())

    def all_there(self):
        self.deploy("risk")
        self.deploy("desk")
        self.load("desk", "Trades", "TRADE", TRADES)
        self.load("desk", "Prices", "PRICE", PRICES)
        self.load("risk", "Limits", "LIMIT_OF", LIMITS)

    def test_each_team_asks_on_its_own_deployment_with_rights_on_the_others_product_alone(self):
        positions = "|#P{@desk::Book.positions}#->sort(ascending(~SYMBOL))"
        self.deploy("risk")
        not_there = ["@desk::Book.positions", "is not there as this model has it", "deploy @desk::On first"]
        self.refused(not_there, self.ask, "risk", positions)
        self.all_there()
        if self.accounts:
            self.refused(["may not read", "@desk::Book.positions", "ask for access to it"], self.ask, "risk", positions)
        self.give("desk", "desk::Book", ["positions", "known"], ["trades_of"], to="risk")
        held = [("AAPL", 70, WORTH["AAPL"]), ("MSFT", 50, WORTH["MSFT"]), ("TSLA", 10, WORTH["TSLA"])]
        self.assertEqual(self.ask("risk", positions), held)
        self.assertEqual(
            sorted(self.ask("risk", "{s: String[1]|#P{@desk::Book.trades_of($s)}#}", {"s": "AAPL"})),
            [("t1", "AAPL", 100), ("t2", "AAPL", -30)],
        )
        # given a value of the row beside it, by a function that is given one
        each = "|#P{@desk::Book.positions}#->extend(~[N: p|@risk::trades($p.SYMBOL)])->select(~[SYMBOL, N])"
        self.assertEqual(sorted(self.ask("risk", each)), [("AAPL", 2), ("MSFT", 1), ("TSLA", 1)])
        # RISK's class beside the desk's, by a model join over the desk's data space
        both = "|@desk::Position.all()->project(~[s: x|$x.symbol, v: x|$x.value, m: x|$x.limit.most])"
        both += "->sort(ascending(~s))"
        joined = [(symbol, WORTH[symbol], MOST[symbol]) for symbol in ("AAPL", "MSFT", "TSLA")]
        self.assertEqual(self.ask("risk", both + "->withMapping(@risk::Joined)"), joined)
        over = "|@desk::Position.all()->filter(x|$x.value > $x.limit.most)->project(~[s: x|$x.symbol])"
        self.assertEqual(self.ask("risk", over + "->withMapping(@risk::Joined)"), [("AAPL",)])
        # FINANCE deploys nothing, and uses the classes of both
        self.give("desk", "desk::Book", ["positions"], [], to="fin")
        self.give("risk", "risk::Product", ["limits"], [], to="fin")
        self.assertEqual(self.ask("fin", both.replace("limit.", "allowed.") + "->withMapping(@fin::Joined)"), joined)
        self.assertEqual(self.deploy("fin"), [])
        # what is not a team's own
        theirs = "|#I{@desk::Trades.TRADE}#"
        self.refused(["@risk::On does not load it", "through that team's data product"], self.ask, "risk", theirs)
        if self.accounts:
            self.refused([], self.ask, "risk", theirs, on="desk")

    def test_who_only_asks_names_the_data_space_and_writes_nothing(self):
        self.all_there()
        self.give("desk", "desk::Book", ["positions"], ["trades_of"], to="fin")
        self.give("risk", "risk::Product", ["limits"], [], to="fin")
        worth = "|@desk::Position.all()->project(~[s: x|$x.symbol, v: x|$x.value])->sort(ascending(~s))"
        for through in ("@desk::Positions", "@desk::Positions->get('model')"):
            self.assertEqual(self.rows("fin", f"{worth}->from({through})"), list(WORTH.items()))
        self.assertEqual(sorted(self.rows("fin", "|#P{@desk::Book.trades_of('MSFT')}#")), [("t3", "MSFT", 50)])
        most = "|@desk::Position.all()->project(~[s: x|$x.symbol, m: x|$x.allowed.most])->sort(ascending(~s))"
        self.assertEqual(self.rows("fin", most + "->withMapping(@fin::Joined)"), list(MOST.items()))
        # and in SQL, by the access point's name
        in_sql = """|#SQL{ select "SYMBOL", "VALUE" from p('@desk::Book.positions') order by "SYMBOL" }#"""
        self.assertEqual(self.rows("fin", in_sql), list(WORTH.items()))
        of_one = "{s: String[1]|#SQL{ select * from p('@desk::Book.trades_of($s)') }#}"
        self.assertEqual(self.rows("fin", of_one, None, None, {"s": "MSFT"}), [("t3", "MSFT", 50)])
        # the desk's product in a second database: which one is the asker's to say
        second = self.model(
            (
                f"Deployment {self.own}fin::On {{ deploys: [ ];",
                f"Deployment {self.own}fin::On {{ deploys: [ {self.own}desk::Trades, {self.own}desk::Prices, {self.own}desk::Book ];",
            ),
            (
                f"RelationalDatabaseConnection {self.own}fin::Db {{ store: {self.own}desk::DB; {self.connection()} }}",
                (
                    f"RelationalDatabaseConnection {self.own}fin::Db {{ store: {self.own}desk::DB; type: DuckDB; specification: DuckDB "
                    "{ path: 'another.duckdb'; }; auth: Test; }"
                ),
            ),
        )
        words = ["@desk::Book", "in more than one database", "@desk::On, @fin::On", "the caller's to say"]
        self.refused(words, self.rows, "fin", worth + "->from(@desk::Positions)", second)
        self.assertEqual(
            self.rows("fin", worth + "->from(@desk::Positions)", second, f"{self.own}desk::On"), list(WORTH.items())
        )

    def test_what_the_desk_has_not_deployed_changes_nothing_for_anyone(self):
        self.all_there()
        self.give("desk", "desk::Book", ["positions"], [], to="risk")
        newer = self.model(
            ("VALUE: r|$r.QTY * $r.PX]", "VALUE: r|$r.QTY * $r.PX * 2, FEE: r|$r.QTY * 3]"),
            ("->select(~[SYMBOL, QTY, VALUE]))", "->select(~[SYMBOL, QTY, VALUE, FEE]))"),
        )
        worth = "|#P{@desk::Book.positions}#->select(~[SYMBOL, VALUE])->sort(ascending(~SYMBOL))"
        self.assertEqual(self.ask("risk", worth, model=newer), list(WORTH.items()))
        fee = "|#P{@desk::Book.positions}#->select(~[SYMBOL, FEE])->sort(ascending(~SYMBOL))"
        words = ["@desk::Book.positions", "is not there as this model has it", "deploy @desk::On first", "FEE"]
        self.refused(words, self.ask, "risk", fee, model=newer)
        self.deploy("desk", newer)
        self.assertEqual(self.ask("risk", worth, model=newer), [(s, v * 2) for s, v in WORTH.items()])
        self.assertEqual(self.ask("risk", fee, model=newer), [("AAPL", 210), ("MSFT", 150), ("TSLA", 30)])

    def test_a_class_with_dates_reads_a_product_that_is_itself_written_over_one(self):
        self.all_there()
        self.give("desk", "desk::Book", ["known"], [], to="risk")
        # t1 is corrected, t4 is gone and t5 is new
        self.load("desk", "Trades", "TRADE", "ID,SYMBOL,QTY\nt1,AAPL,60\nt2,AAPL,-30\nt3,MSFT,50\nt5,TSLA,7\n")
        shown = "|@desk::Shown.all(%latest)->project(~[id: x|$x.id, qty: x|$x.qty])->sort(ascending(~id))"
        shown += "->withMapping(@desk::Known)"
        for team in ("desk", "risk"):
            past = shown.replace("%latest", f"%{datetime.date(2026, 12, 1)}")
            if team == "desk" and not self.accounts:
                # a file's own product is worked out from its tables for a class with dates
                for asked in (shown, past):
                    self.refused(["asked with a processing date", "what it is mapped to reads"], self.ask, team, asked)
                continue
            self.assertEqual(self.ask(team, shown), [("t1", 60), ("t2", -30), ("t3", 50), ("t5", 7)])
            self.refused(["a class with a date is not read yet from @desk::Book.known"], self.ask, team, past)

    def shared(self):
        """The desk's product is RISK's to read, and RISK's is FINANCE's, each with what says when it was refreshed."""
        records = ["refreshed", "refreshed_from"]
        states = ["positions_refreshed", "trades_of_refreshed"]
        self.all_there()
        self.give("desk", "desk::Book", ["positions", *states], ["trades_of"], to="risk")
        self.deploy("risk", deployment="Shares")
        self.give("risk", "risk::Over", ["worth", "kept", "worth_refreshed", "kept_refreshed", *records], [], to="fin")
        self.deploy("fin", deployment="Shares")

    def held(self):
        rows = self.ask("risk", "|#P{@risk::Over.kept}#->sort(ascending(~SYMBOL))")
        return {symbol: (value, quantity) for symbol, value, quantity in rows}

    def test_a_team_keeps_and_shares_what_it_works_out_over_anothers_product(self):
        self.all_there()
        if self.accounts:
            # what is read first, then what says its state: each is asked for before anything is made
            views, functions = [], []
            for each, given in (("positions", views), ("trades_of", functions), ("positions_refreshed", views)):
                self.refused([f"@desk::Book.{each}", "ask for access to it"], self.deploy, "risk", deployment="Shares")
                given.append(each)
                self.give("desk", "desk::Book", views, functions, to="risk")
            words = ["@desk::Book.trades_of_refreshed", "ask for access to it"]
            self.refused(words, self.deploy, "risk", deployment="Shares")
        self.shared()
        self.assertEqual(self.held(), {})
        counted = [("AAPL", 2), ("MSFT", 1), ("TSLA", 1)]
        self.assertEqual(sorted(self.ask("risk", "|#P{@risk::Over.counted}#")), counted)
        # one batch of each of the desk's two feeds; RISK's own first
        positions = f"{self.own}desk::Book.positions"
        first = {"WORTH": (False, f"{positions} 2"), "HELD": (False, f"{self.own}risk::Kept 1, {positions} 2")}
        self.assertEqual(self.refresh(), first)
        worth = {"AAPL": (WORTH["AAPL"], 70), "MSFT": (WORTH["MSFT"], 50), "TSLA": (WORTH["TSLA"], 10)}
        self.assertEqual(self.held(), worth)
        self.assertEqual({done for done, _ in self.refresh().values()}, {True})
        # what is read straight moves by itself; what is kept, as RISK refreshes it
        self.load("desk", "Prices", "PRICE", PRICES.replace("400", "401"))
        self.assertEqual(self.held(), worth)
        # what is counted is of the positions and of the trades
        self.assertEqual(
            {k: n for k, (n, _) in self.refreshed("risk", "risk::Over").items()}, {"worth": 3, "kept": 1, "counted": 4}
        )
        seen = {
            ("worth", "risk::Over.worth"): (True, 3),
            ("worth", "desk::Book.positions"): (False, 3),
            ("kept", "risk::Over.kept"): (True, 1),
            ("kept", "desk::Book.positions"): (False, 2),
        }
        self.assertEqual(self.behind("fin", "fin::Seen"), seen)
        self.assertEqual({done for done, _ in self.refresh().values()}, {False})
        self.assertEqual(self.held()["MSFT"], (Decimal(20050), 50))
        self.assertEqual({k: n for k, (n, _) in self.refreshed("fin", "fin::Seen").items()}, {"worth": 3, "kept": 2})
        # another logic with no row landed: behind too, and told all the way
        before = self.refreshed("fin", "fin::Seen")
        twice = self.model(("$r.QTY * $r.PX]", "$r.QTY * $r.PX * 2]"))
        self.deploy("desk", twice)
        after = self.refreshed("fin", "fin::Seen")
        self.assertEqual(after["worth"][0], before["worth"][0])
        self.assertNotEqual(after["worth"][1], before["worth"][1])
        self.assertEqual({done for done, _ in self.refresh(twice).values()}, {False})
        self.assertEqual(self.held()["MSFT"], (Decimal(40100), 50))
        # no row at all is of a state too
        none = self.model(
            ("->select(~[SYMBOL, QTY, VALUE]))", "->select(~[SYMBOL, QTY, VALUE])->filter(r|$r.QTY > 100))")
        )
        self.deploy("desk", none)
        self.refused(["the snapshot of WORTH is empty"], self.refresh, none)
        empty = ["WORTH", "HELD"]
        self.assertEqual(self.refresh(none, may_be_empty=empty)["WORTH"], (False, f"{positions} 3"))
        self.assertEqual(self.held(), {})
        self.assertEqual({done for done, _ in self.refresh(none, may_be_empty=empty).values()}, {True})

    def test_what_the_desk_lands_while_risk_refreshes_is_in_it_whole_or_not_at_all(self):
        if not self.accounts:
            self.skipTest("a DuckDB file is one writer's at a time")
        self.shared()
        price, landing = 400, True

        def lands():
            nonlocal price
            while landing:
                self.load("desk", "Prices", "PRICE", PRICES.replace("400", str(price + 1)))
                price += 1

        desk = threading.Thread(target=lands)
        desk.start()
        try:
            for _ in range(6):
                try:
                    read = self.refresh()["WORTH"][1]
                except Exception as moved:  # noqa: BLE001 -- the database's own, of no one class
                    self.assertIn(f"changed while {self.own}risk::Kept was refreshed", str(moved))
                    continue
                # number 2 is the price of 400, and each load after it one more
                number = int(read.rpartition(" ")[2])
                self.assertEqual(self.held()["MSFT"], (Decimal(50 * (398 + number)), 50), read)
        finally:
            landing = False
            desk.join()
        self.refresh()
        self.assertEqual(self.held()["MSFT"], (Decimal(50 * price), 50))

    def test_a_product_that_an_earlier_lite_deployed_is_read_as_ever_and_built_on_once_it_is_deployed_again(self):
        self.all_there()
        self.give("desk", "desk::Book", ["positions"], ["trades_of"], to="risk")
        schema = (self.own + "desk::Book").replace("::", "__")
        points = "positions", "trades_of", "known"
        for name in ("refreshed", "refreshed_from", *(f"{point}_refreshed" for point in points)):
            self.sql("desk", f"DROP VIEW {schema}.{name}")
        asked = "|#P{@desk::Book.positions}#->select(~[SYMBOL, VALUE])->sort(ascending(~SYMBOL))"
        self.assertEqual(self.ask("risk", asked), list(WORTH.items()))
        words = ["@desk::Book.positions_refreshed", "is not there as this model has it", "deploy @desk::On first"]
        self.refused(words, self.deploy, "risk", deployment="Shares")
        # what was given on the access points stays, and what is new is given
        self.deploy("desk")
        self.assertEqual(self.ask("risk", asked), list(WORTH.items()))
        self.give("desk", "desk::Book", ["positions_refreshed", "trades_of_refreshed"], [], to="risk")
        self.deploy("risk", deployment="Shares")
        self.assertEqual({done for done, _ in self.refresh().values()}, {False})

    def test_the_name_of_an_access_points_state_is_lites_and_needs_room(self):
        self.all_there()
        point = f"%s: LH(|#I{{{self.own}desk::Prices.PRICE}}#->latest()->select(~[SYM])),\n      known ('The"
        clashes = self.model(("known ('The", point % "Known_Refreshed"))
        words = [
            "@desk::Book.Known_Refreshed has the name of the view that legend-lite makes beside known",
            "another name",
        ]
        self.refused(words, self.deploy, "desk", clashes)
        # one that ends so and stands beside none is anybody's
        self.deploy("desk", self.model(("known ('The", point % "last_refreshed")))
        if self.longest is None:
            return
        long = "p" * (self.longest - len("_refreshed") + 1)
        text = self.model(
            ("known ('The", point % long),
            (
                "Book.positions}#->select(~[SYMBOL, VALUE]) )",
                f"Book.{long}}}#->extend(~[VALUE: p|1])->rename(~SYM, ~SYMBOL) )",
            ),
        )
        told = {row["access_point"]: row["kind"] for row in self.deploy("desk", text) if row["access_point"]}
        self.assertIn("would be longer than", told[f"{self.own}desk::Book.{long}_refreshed"])
        self.refused(
            [f"@desk::Book.{long}", "is not kept or shared", "would be longer than"],
            self.deploy,
            "risk",
            text,
            "Shares",
        )

    def test_a_view_of_a_column_of_anothers_that_is_not_deployed(self):
        self.all_there()
        text = self.model()
        kept = text[text.index("[\n  WORTH(") : text.index(f"Deployment {self.own}risk::On")]
        now = f"#P{{{self.own}desk::Book.known}}#->select(~[ID, QTY])"
        # as it is, with no column named: what a database that folds a bare name has to be told
        whole = f"WHOLE( |#P{{{self.own}desk::Book.known}}# ) pk=[ ID ] writeMode=BatchMilestoned;"
        model = text.replace(kept, f"[\n  NOW( |{now} ) pk=[ ID ] writeMode=BatchMilestoned;\n  {whole}\n]\n").replace(
            f"{self.own}risk::Kept, {self.own}risk::Over", f"{self.own}risk::Kept"
        )
        self.give("desk", "desk::Book", ["known", "known_refreshed"], [], to="risk")
        self.deploy("risk", model, "Shares")
        self.assertEqual(
            {name: done for name, (done, _) in self.refresh(model).items()}, {"NOW": False, "WHOLE": False}
        )
        for kept in ("NOW", "WHOLE"):
            self.assertEqual(self.sql("risk", f"SELECT COUNT(*) FROM {self.schemas['r']}.{kept}")[0][0], 4)
        self.assertEqual({done for done, _ in self.refresh(model).values()}, {True})
        # the desk's text has a column that it has not deployed
        its = f"QTY: t|$t.qty])->withMapping({self.own}desk::Loaded"
        self.assertIn(its, model)
        newer = model.replace(its, its.replace("])", ", TWICE: t|$t.qty * 2])"))
        newer = newer.replace(now, now.replace("QTY]", "QTY, TWICE]"))
        words = ["@desk::Book.known", "is not there as this model has it", "deploy @desk::On first", "TWICE"]
        self.refused(words, self.deploy, "risk", newer, "Shares")
        self.refused(words, self.refresh, newer)
        self.assertEqual({done for done, _ in self.refresh(model).values()}, {True})

    def one(self, team, of=None):
        """``team``'s part of the round, its rows those of ``of``'s product, or of its own feed."""
        name, group = team.upper(), self.schemas[team[0]]
        rows = f"#I{{{self.own}{team}::Feed.{name}_ROWS}}#->latest()"
        if of is not None:
            rows = f"#P{{{self.own}{of}::Out.held}}#"
        return ONE.format(o=self.own, t=team, n=name, g=group, of=rows, c=self.connection())

    def test_a_round_of_three_that_no_model_has_whole_is_refused_by_the_deploy_that_closes_it(self):
        shared = ["held", "held_refreshed", "refreshed_from"]
        desk = self.one("desk")
        for team, model, to in (
            ("desk", desk, "risk"),
            ("risk", self.one("risk", "desk") + desk, "fin"),
            ("fin", self.one("fin", "risk") + self.one("risk"), "desk"),
        ):
            self.deploy(team, model, "Round")
            self.give(team, f"{team}::Out", shared, [], to=to)
            if team == "desk":
                path = self.folder / "rows.csv"
                path.write_text("ID\na\nb\n", encoding="utf-8")
                feed = f"{self.own}desk::Feed"
                ll.load(model, f"{self.own}desk::Round", feed, {"DESK_ROWS": path}, **self.session("desk"))
            views = f"{self.own}{team}::Views"
            (kept,) = ll.refresh(model, f"{self.own}{team}::Round", views, **self.session(team))
            self.assertEqual((kept["already_landed"], kept["inserted"]), (False, 2))
        # FINANCE read a state of RISK's, and of the desk behind that it says the name alone
        rows = self.sql(
            "fin", f"SELECT reads, direct, number FROM {self.own}fin__Out.refreshed_from ORDER BY direct DESC"
        )
        self.assertEqual(
            [tuple(r) for r in rows],
            [(f"{self.own}risk::Out.held", True, 1), (f"{self.own}desk::Out.held", False, None)],
        )
        closes = self.one("desk", "fin") + self.one("fin")
        words = ["@desk::Out.held reads @fin::Out.held, which stands on @desk::Out.held"]
        self.refused(words, self.deploy, "desk", closes, "Round")
        still = ll.run_query(
            desk, f"|#P{{{self.own}desk::Out.held}}#", f"{self.own}desk::Round", **self.session("desk")
        )
        self.assertEqual(sorted(row["ID"] for row in still), ["a", "b"])

    def test_a_team_holds_no_more_of_another_than_what_it_published(self):
        self.all_there()
        self.give("desk", "desk::Book", ["positions"], [], to="risk")
        theirs = ll.publish(self.model(), [f"{self.own}desk::Positions"])
        for private in ("Ingest", "TRADE", "PRICE", "#I{", "groupBy", "risk::"):
            self.assertNotIn(private, theirs)
        beside = {"dependencies": [theirs]}
        own = self.model(of=RISK)
        self.assertEqual(ll.check(own, **beside), [])
        ll.deploy(own, f"{self.own}risk::On", **beside, **self.session("risk"))
        both = "|@desk::Position.all()->project(~[s: x|$x.symbol, v: x|$x.value, m: x|$x.limit.most])"
        both += "->sort(ascending(~s))->withMapping(@risk::Joined)"
        joined = [(symbol, WORTH[symbol], MOST[symbol]) for symbol in ("AAPL", "MSFT", "TSLA")]
        self.assertEqual(self.ask("risk", both, model=own, **beside), joined)
        product = "|#P{@desk::Book.positions}#->select(~[SYMBOL, VALUE])->sort(ascending(~SYMBOL))"
        self.assertEqual(self.ask("risk", product, model=own, **beside), list(WORTH.items()))
        # by the data space's name alone, and nothing of RISK's
        held = "|@desk::Position.all()->project(~[s: x|$x.symbol, q: x|$x.qty])->sort(ascending(~s))"
        quantities = [("AAPL", 70), ("MSFT", 50), ("TSLA", 10)]
        self.assertEqual(self.rows("risk", held + "->from(@desk::Positions)", "", **beside), quantities)
        # a product of RISK's that has no class yet is given its first, which FINANCE asks, holding what RISK publishes alone
        named = (f"{self.own}risk::Bare", f"{self.own}risk::First")
        first = ll.first_data_space(own, *named, **beside)
        self.assertIn(f"model ('Its classes') Model {{ mapping: {self.own}risk::mapping::Model; }} [ ]", first.model)
        its = ll.publish(first.model + "\n" + first.text, [named[1]], **beside)
        self.give("risk", "risk::Bare", ["limits"], [], to="fin")
        most = "|@risk::domain::Limits.all()->project(~[s: x|$x.sym, m: x|$x.most])->sort(ascending(~s))"
        limits = [("AAPL", MOST["AAPL"]), ("MSFT", MOST["MSFT"])]
        self.assertEqual(self.rows("fin", most + "->from(@risk::First)", "", dependencies=[its]), limits)
        with self.assertRaisesRegex(Exception, "ask its owner for a data space"):
            ll.first_data_space(own, f"{self.own}desk::Book", f"{self.own}risk::Second", **beside)
        # what is the desk's is named with the way through
        included = own.replace(f"include dataspace {self.own}desk::Positions", f"include mapping {self.own}desk::Held")
        self.assertIn("name its data space instead", ll.check(included, **beside)[0]["message"])
        deployed = own.replace(f"[ {self.own}risk::Limits, ", f"[ {self.own}risk::Limits, {self.own}desk::Book, ")
        self.assertIn("another team's", ll.check(deployed, **beside)[0]["message"])

    def test_nothing_another_team_is_told_names_what_is_the_desks_own(self):
        # what is the desk's own says so in its name: what it loads and keeps, where, and what it computes with
        o = f"{self.own}desk::"
        summed = (
            f"#I{{{o}HushFeed.HUSH_TRADE}}#->latest()\n        ->groupBy(~[SYMBOL], ~[QTY: t|$t.QTY : y|$y->sum()])"
        )
        views = f"Ingest {o}HushViews autoTrigger=true datasetGroup={self.own}hush_tables"
        views += f" [ HUSH_HELD( |{summed} ) pk=[ SYMBOL ] writeMode=BatchMilestoned; ]\n"
        wrong = f"numbers: LH(|#I{{{o}HushFeed.HUSH_TRADE}}#->latest()->extend(~[HUSH_N: t|$t.SYMBOL->parseInteger()])"
        text = self.model(
            (f"{o}Trades", f"{o}HushFeed"),
            (f"{o}Trade", f"{o}HushTrade"),
            (f"{o}Prices", f"{o}HushMarks"),
            (f"{o}Loaded", f"{o}HushMapping"),
            (f"{o}loaded", f"{o}hush_rows"),
            ("TRADE", "HUSH_TRADE"),
            ("PRICE", "HUSH_PRICE"),
            ("PX", "HUSH_PX"),
            (f"datasetGroup={self.schemas['d']}", f"datasetGroup={self.own}hush_tables"),
            (summed, f"#I{{{o}HushViews.HUSH_HELD}}#->latest()->select(~[SYMBOL, QTY])"),
            (f"Deployment {o}On {{ deploys: [", f"{views}Deployment {o}On {{ deploys: [ {o}HushViews,"),
            ("      known (", f"      {wrong}->filter(t|$t.HUSH_N > 0)->select(~[ID])),\n      known ("),
        )
        text += f"\n###DataSpace\nDataSpace {o}Dated {{ executionContexts: [ {{ name: 'on'; mapping: {o}Known; }} ];"
        text += " defaultExecutionContext: 'on'; }"
        theirs = ll.publish(text, [f"{o}Positions", f"{o}Dated"])
        dated = "|@desk::Shown.all(%latest)->project(~[id: x|$x.id])->sort(ascending(~id))"
        product = "|#P{@desk::Book.positions}#->select(~[SYMBOL, QTY])->sort(ascending(~SYMBOL))"
        worth = "|@desk::Position.all()->project(~[s: x|$x.symbol, v: x|$x.value])->sort(ascending(~s))"
        asked = (
            product,
            product.replace("QTY", "FEE"),
            worth + "->from(@desk::Positions)",
            "|#P{@desk::Book.trades_of('MSFT')}#",
            "|#P{@desk::Book.trades_of}#",
            "|#P{@desk::Book.trades}#",
            "|#P{@desk::Book.numbers}#",
            dated + "->from(@desk::Dated)",
            dated.replace("%latest", "%2026-12-01") + "->from(@desk::Dated)",
        )
        told = [theirs]

        def ask_all():
            for query in asked:
                try:
                    said = self.rows("risk", query, "", dependencies=[theirs])
                except Exception as refused:  # noqa: BLE001 -- whatever the database or lite says is what is read here
                    said = refused
                told.append(str(said))

        self.deploy("risk", text)
        ask_all()
        self.deploy("desk", text)
        self.load("desk", "HushFeed", "HUSH_TRADE", TRADES, model=text)
        self.load("desk", "HushMarks", "HUSH_PRICE", PRICES.replace("PX", "HUSH_PX"), model=text)
        if self.accounts:
            ask_all()
        self.give("desk", "desk::Book", ["positions", "known", "numbers"], ["trades_of"], to="risk")
        ask_all()
        for each in told:
            self.assertNotIn("hush", each.lower())
        # the database's own refusals are among them, one raised in the product's logic too, and the answers are right
        words = ["is not there as this model has it", "Could not convert string '<computed>'"]
        for each in words + ["may not read"] * self.accounts:
            self.assertTrue(any(each in said for said in told), each)
        self.assertEqual(told[-len(asked)], str([("AAPL", 70), ("MSFT", 50), ("TSLA", 10)]))

    def of_two(self, team, views, points, barrier="", says="", follows=False):
        """``team``'s part, each view and access point of what its text reads: a feed, a view or an access point, by its path;
        the ``barrier`` of its views, and the class of what its loads ``say`` of themselves; its views' too where they
        ``follow`` them."""
        name = f"{team.upper()}_ROWS"

        def read(of):
            each = [
                f"#P{{{self.own}{path}}}#" if "::Out." in path else f"#I{{{self.own}{path}}}#->latest()" for path in of
            ]
            first, *more = (f"{rows}->select(~[ID])" for rows in each)
            return first + "".join(f"->concatenate({rows})" for rows in more) + "->distinct()"

        # a product keeps its columns' types, whatever it comes to read: a text of any length
        as_text = "->extend(~T: r|$r.ID->toString())->select(~[T])->rename(~T, ~ID)"
        return OF_TWO.format(
            o=self.own,
            t=team,
            n=name.removesuffix("_ROWS"),
            g=self.schemas[team[0]],
            c=self.connection(),
            barrier=barrier and f"barrier={{latest | {barrier}}} ",
            says=says and f"batchAttributesType={self.own}{says} ",
            follows=f"batchAttributesType={self.own}{says} autoTrigger=true " if follows else "",
            views=" ".join(f"{k}( |{read(of)} ) pk=[ ID ] writeMode=BatchMilestoned;" for k, of in views.items()),
            points=", ".join(f"{p}: LH(|{read(of)}{as_text})" for p, of in points.items()),
        )

    def load_two(self, team, model, *rows, **said):
        self.files += 1
        path = self.folder / f"two{self.files}.csv"
        path.write_text("\n".join(["ID", *rows, ""]), encoding="utf-8")
        its = {f"{team.upper()}_ROWS": path}
        ll.load(model, f"{self.own}{team}::Round", f"{self.own}{team}::Feed", its, **self.session(team), **said)

    def refresh_two(self, model, **more):
        """RISK's refresh of what it keeps: whether each view had landed already."""
        place = f"{self.own}risk::Round", f"{self.own}risk::Views"
        return {row["already_landed"] for row in ll.refresh(model, *place, **self.session("risk"), **more)}

    def test_a_barrier_waits_for_another_teams_product(self):
        """RISK's view waits until its own feed and the desk's product are both new."""
        feeds = {team: f"{team}::Feed.{team.upper()}_ROWS" for team in ("desk", "risk")}
        both = "$latest->filter(r | $r.is_new)->size() == 2"
        risk = self.of_two("risk", {"BOTH": [feeds["risk"], "desk::Out.one"]}, {"its": ["risk::Views.BOTH"]}, both)
        model = risk + self.of_two("desk", {"HELD": [feeds["desk"]]}, {"one": [feeds["desk"]]})
        self.deploy("desk", model, "Round")
        self.give("desk", "desk::Out", ["one", "one_refreshed"], [], to="risk")
        self.deploy("risk", model, "Round")

        def kept():
            rows = self.sql("risk", f"SELECT ID FROM {self.schemas['r']}.BOTH WHERE LAKE_OUT_ID = 999999999")
            return sorted(row[0] for row in rows)

        def waits(rows):
            words = ["the views of @risk::Views wait", "last batches of @risk::Feed and @desk::Out.one"]
            self.refused(words, self.refresh_two, model)
            self.assertEqual(kept(), rows)

        self.load_two("risk", model, "x")
        waits([])
        self.load_two("desk", model, "a")
        self.assertEqual(self.refresh_two(model), {False})
        self.assertEqual(kept(), ["a", "x"])
        self.assertEqual(self.refresh_two(model), {True})
        self.load_two("desk", model, "b")
        waits(["a", "x"])
        self.load_two("risk", model, "y")
        self.assertEqual(self.refresh_two(model), {False})
        self.assertEqual(kept(), ["b", "y"])
        self.load_two("risk", model, "z")
        waits(["b", "y"])
        self.assertEqual(self.refresh_two(model, ignore_barrier=True), {False})
        self.assertEqual(kept(), ["b", "z"])

    def of_days(self, desk, risk):
        """Both teams' parts, deployed, with the class that their loads' days are of, and RISK let read the desk's ``one``."""
        model = f"\n###Pure\nClass {self.own}shared::Day {{ businessDate: StrictDate[1]; }}\n{desk}{risk}"
        self.deploy("desk", model, "Round")
        self.give("desk", "desk::Out", ["one", "one_refreshed"], [], to="risk")
        self.deploy("risk", model, "Round")
        return model

    def day_of(self, team, point):
        state = f"{self.own}{team}__Out.{point}_refreshed"
        said = self.sql(team, f"SELECT batch_attributes FROM {state} WHERE direct IS NULL")[0][0]
        return (json.loads(said) if isinstance(said, str) else said or {}).get("businessDate")

    def test_a_product_says_which_day_it_holds(self):
        """What the loads behind a product say of themselves, where they all say the same, however many teams it goes through."""
        feeds = {team: f"{team}::Feed.{team.upper()}_ROWS" for team in ("desk", "risk")}
        its = f"$latest->extend(~DAY: r | $r.batch_attributes->to(@{self.own}shared::Day).businessDate)"
        same = f"$latest->filter(r | $r.batch_id->isEmpty())->size() == 0 && {its}->distinct(~[DAY])->size() == 1"
        views = {"BOTH": [feeds["risk"], "desk::Out.one"], "MINE": [feeds["risk"]]}
        points = {"both": ["risk::Views.BOTH"], "mine": ["risk::Views.MINE"], "live": [feeds["risk"], "desk::Out.one"]}
        risk = self.of_two("risk", views, points, same, "shared::Day")
        desk = self.of_two("desk", {"HELD": [feeds["desk"]]}, {"one": [feeds["desk"]]}, says="shared::Day")
        model = self.of_days(desk, risk)
        says = self.day_of

        def of_risk():
            return [says("risk", point) for point in ("both", "mine", "live")]

        monday, tuesday = MONDAY, TUESDAY
        self.assertEqual([says("desk", "one"), *of_risk()], [None] * 4)
        self.load_two("desk", model, "a", **monday)
        self.assertEqual([says("desk", "one"), *of_risk()], ["2026-11-23", None, None, None])
        self.load_two("risk", model, "x", **monday)
        self.assertEqual(of_risk(), [None, None, "2026-11-23"])
        self.assertEqual(self.refresh_two(model), {False})
        self.assertEqual(of_risk(), ["2026-11-23"] * 3)
        # the desk's rows are the same on Tuesday: they are another day's all the same, and RISK's wait for their own
        self.load_two("desk", model, "a", request="tuesday", **tuesday)
        self.assertEqual([says("desk", "one"), *of_risk()], ["2026-11-24", "2026-11-23", "2026-11-23", None])
        self.refused(["the views of @risk::Views wait"], self.refresh_two, model)
        self.load_two("risk", model, "x", request="tuesday", **tuesday)
        self.assertEqual(self.refresh_two(model), {False})
        self.assertEqual(of_risk(), ["2026-11-24"] * 3)
        self.assertEqual(self.refresh_two(model), {True})
        # one that is told to go on where the days differ says none of what it read of both
        self.load_two("risk", model, "x", "y", **monday)
        self.assertEqual(self.refresh_two(model, ignore_barrier=True), {False})
        self.assertEqual(of_risk(), [None, "2026-11-23", None])

    def test_a_load_says_nothing_of_the_rows_that_other_loads_brought(self):
        """A view that follows its team's feed: the batch that lands carries what that load said, and its rows are another's too."""
        feeds = {team: f"{team}::Feed.{team.upper()}_ROWS" for team in ("desk", "risk")}
        views, points = {"BOTH": [feeds["risk"], "desk::Out.one"]}, {"both": ["risk::Views.BOTH"]}
        model = self.of_days(
            self.of_two("desk", {"HELD": [feeds["desk"]]}, {"one": [feeds["desk"]]}, says="shared::Day"),
            self.of_two("risk", views, points, says="shared::Day", follows=True),
        )

        def shown():
            return sorted(row[0] for row in self.sql("risk", f"SELECT ID FROM {self.own}risk__Out.both"))

        self.load_two("desk", model, "a", **MONDAY)
        self.load_two("risk", model, "x", **MONDAY)
        self.assertEqual((self.day_of("risk", "both"), shown()), ("2026-11-23", ["a", "x"]))
        self.load_two("risk", model, "y", **TUESDAY)
        self.assertEqual((self.day_of("risk", "both"), shown()), (None, ["a", "y"]))

    def test_a_refresh_by_a_text_older_than_what_the_other_team_deployed(self):
        """The desk has come to read a view of RISK's, and RISK's model does not say so yet."""
        self.by_an_older_text(["risk::Feed.RISK_ROWS"], stuck=False)

    def test_a_refresh_by_an_older_text_whose_view_would_stand_on_itself(self):
        """The same, where RISK's view reads the desk's product too."""
        self.by_an_older_text(["risk::Feed.RISK_ROWS", "desk::Out.other"], stuck=True)

    def test_a_refresh_by_an_older_text_whose_barrier_was_asked_of_what_then_moved(self):
        """The same, where RISK's views have a barrier: it is asked of the desk's product before RISK's own view lands, on which
        that product now stands."""
        landed = "$latest->filter(r | $r.batch_id->isEmpty())->size() == 0"
        self.by_an_older_text(["risk::Feed.RISK_ROWS"], stuck=True, barrier=landed)

    def test_a_barrier_over_a_product_that_stands_on_its_own_views_is_told_so(self):
        """RISK waits for the day of the desk's product, which reads a view of the same ingest: only this refresh moves that view,
        so the product cannot say the day before it."""
        feeds = {team: f"{team}::Feed.{team.upper()}_ROWS" for team in ("desk", "risk")}
        its = f"$latest->extend(~DAY: r | $r.batch_attributes->to(@{self.own}shared::Day).businessDate)"
        same = f"$latest->filter(r | $r.batch_id->isEmpty())->size() == 0 && {its}->distinct(~[DAY])->size() == 1"
        views = {"OWN": [feeds["risk"]], "OVER": ["desk::Out.one"]}
        day = f"\n###Pure\nClass {self.own}shared::Day {{ businessDate: StrictDate[1]; }}\n"
        risk = self.of_two("risk", views, {"own": ["risk::Views.OWN"]}, same, "shared::Day")
        first = (
            day + self.of_two("desk", {"HELD": [feeds["desk"]]}, {"one": [feeds["desk"]]}, says="shared::Day") + risk
        )
        one = {"one": [feeds["desk"], "risk::Out.own"]}
        model = day + self.of_two("desk", {"HELD": [feeds["desk"]]}, one, says="shared::Day") + risk
        self.deploy("desk", first, "Round")
        self.give("desk", "desk::Out", ["one", "one_refreshed"], [], to="risk")
        self.deploy("risk", first, "Round")
        self.give("risk", "risk::Out", ["own", "own_refreshed"], [], to="desk")
        self.deploy("desk", model, "Round")
        self.load_two("desk", model, "a", **MONDAY)
        self.load_two("risk", model, "x", **MONDAY)
        self.assertIsNone(self.day_of("desk", "one"))
        words = [
            "the views of @risk::Views wait",
            "@desk::Out.one stands on these views",
            "as they were before this refresh",
        ]
        self.refused(words, self.refresh_two, model)
        self.assertEqual(self.refresh_two(model, ignore_barrier=True), {False})
        self.assertEqual(self.day_of("desk", "one"), "2026-11-23")

    def by_an_older_text(self, theirs, stuck, barrier=""):
        feed = "desk::Feed.DESK_ROWS"
        views = {"FIRST": ["desk::Out.one"], "OWN": theirs, "THIRD": ["desk::Out.other"]}
        risk = self.of_two("risk", views, {"own": ["risk::Views.OWN"]}, barrier)
        points = {"one": [feed], "other": [feed]}
        older = risk + self.of_two("desk", {"HELD": [feed]}, points)
        newer = risk + self.of_two("desk", {"HELD": [feed]}, points | {"one": [feed, "risk::Out.own"]})
        given = {
            "desk": ("risk", ["one", "one_refreshed", "other", "other_refreshed"]),
            "risk": ("desk", ["own", "own_refreshed"]),
        }

        def deployed(team, model):
            self.deploy(team, model, "Round")
            self.give(team, f"{team}::Out", given[team][1], [], to=given[team][0])

        deployed("desk", older)
        deployed("risk", older)
        self.load_two("desk", older, "a", "b")
        self.load_two("risk", older, "x")
        self.assertEqual(self.refresh_two(older), {False})
        deployed("desk", newer)
        self.load_two("risk", older, "y")
        if stuck:
            words = ["@desk::Out.one stands on @risk::Out.own as it is deployed", "refresh @risk::Views by a model"]
            self.refused(words, self.refresh_two, older)
        by = newer if stuck else older
        self.assertEqual(self.refresh_two(by), {False})
        rows = self.sql("risk", f"SELECT ID FROM {self.schemas['r']}.FIRST WHERE LAKE_OUT_ID = 999999999")
        self.assertEqual(sorted(row[0] for row in rows), ["a", "b", "y"])
        self.assertEqual(self.refresh_two(by), {True})
