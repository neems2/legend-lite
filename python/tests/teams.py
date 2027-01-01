"""Teams that use each other's data (docs/designs/2026-12-29-teams-use-each-others-models.md), the same on every database: the
desk loads trades and prices and publishes a product, a class on it and a data space that names the product; RISK joins
its own limits to the desk's class and asks on its own deployment; FINANCE deploys nothing and asks too. Every number is
worked out by hand."""

import datetime
import tempfile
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
[ WORTH( |#P{{{o}desk::Book.positions}}#->select(~[SYMBOL, VALUE]) ) pk=[ SYMBOL ] writeMode=BatchMilestoned; ]
Deployment {o}risk::On {{ deploys: [ {o}risk::Limits, {o}risk::Product ]; history: {o}risk::Db; }}
Deployment {o}risk::Keeps {{ deploys: [ {o}risk::Kept ]; history: {o}risk::Db; }}
Deployment {o}risk::Shares {{ deploys: [ {o}risk::Over ]; history: {o}risk::Db; }}

Deployment {o}fin::On {{ deploys: [ ]; history: {o}fin::Db; }}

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
{{ accessPoints: [ tables ('Its tables') [ worth: LH(|#P{{{o}desk::Book.positions}}#->select(~[SYMBOL, VALUE])) ] ] }}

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


class Teams(unittest.TestCase):
    """The story. A database says how each team signs in (``session``) and how one gives another its product (``give``)."""

    own = ""
    schemas: Mapping[str, str] = MappingProxyType({"d": "desk_tables", "r": "risk_tables"})
    # whether a database has accounts, so that a team given nothing is refused
    accounts = True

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

    def model(self, *edits):
        text = MODEL.format(o=self.own, c=self.connection(), **self.schemas)
        for before, after in edits:
            self.assertIn(before, text)
            text = text.replace(before, after)
        return text

    def deploy(self, team, model=None, deployment="On"):
        return ll.deploy(model or self.model(), f"{self.own}{team}::{deployment}", **self.session(team))

    def load(self, team, ingest, dataset, rows):
        self.files += 1
        path = self.folder / f"{dataset}{self.files}.csv"
        path.write_text(rows, encoding="utf-8")
        return ll.load(
            self.model(), f"{self.own}{team}::On", f"{self.own}{team}::{ingest}", {dataset: path}, **self.session(team)
        )

    def ask(self, team, query, params=None, model=None, on=None):
        """The rows of ``query``, where ``@`` stands for the packages' prefix, on ``team``'s own deployment."""
        return self.rows(team, query, model, f"{self.own}{on or team}::On", params)

    def rows(self, team, query, model=None, *place):
        """The rows of ``query``, asked by ``team`` where ``place`` says, or naming none."""
        asked = query.replace("@", self.own)
        return [tuple(row.values()) for row in ll.run_query(model or self.model(), asked, *place, **self.session(team))]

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
        self.refused(["another team's product yet"], self.deploy, "risk", deployment="Keeps")
        self.refused(["another team's product is not deployed yet"], self.deploy, "risk", deployment="Shares")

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
