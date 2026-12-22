    // ---------------------------------------------------------------------------------------------------------------
    // Risk (2026-12-21): the book under a set of curve scenarios in one query, and each trade's exact delta to each
    // knot's zero rate, both against QuantLib (lr_risk_ref.py).

    /** Each scenario's discount factor on (the left's curve-number column, the left's date column), keyed by the left's
     *  scenario too, bringing the factor as p. */
    static String dfs(String cid, String date, String p) {
        return "  ->extend(~" + p + "_key:x|((($x.sid * 10) + $x." + cid + ") * 100000) + dateDiff(%2026-12-21, $x." + date
                + ", " + DAYS + "))\n  ->join($grid->project(~[" + p + "_k:x|$x.gkey, " + p + ":x|$x.df]), JoinKind.INNER,"
                + " {a,b|$a." + p + "_key == $b." + p + "_k})\n";
    }

    /** Every row once for each scenario. */
    private static final String XS = "  ->join($sids, JoinKind.INNER, {a,b|true})\n";

    /** The curves under each scenario (scen: every knot's shift; only: a filter on it): knots, segments, the grid of
     *  discount factors keyed by scenario, curve and day. A segment carries its two knots' pillars (the valuation date's
     *  node is the 1W knot's) and, after the last knot, the one before it, for the derivatives. */
    static String libCurveS(String only) {
        String scen = "#>{e::DB.scen}#" + only;
        return String.join("",
                "let sids = " + scen + "->filter(x|($x.scurve == 'EUR_D') && ($x.spillar == '1W'))->project(~[sid:x|$x.sid]);\n",
                "let kn = #>{e::DB.knots}#->project(~[curve:x|$x.curve, pillar:x|$x.pillar, kd:x|$x.kd, z:x|$x.z])\n",
                "  ->concatenate(#>{e::DB.knots}#->filter(x|$x.pillar == '1W')->project(~[curve:x|$x.curve, pillar:x|$x.pillar,"
                        + " kd:x|$vd, z:x|$x.z]))\n",
                "  ->join(#>{e::DB.curves}#->project(~[cc:x|$x.curve, interp:x|$x.interp, extrap:x|$x.extrap]), JoinKind.INNER,"
                        + " {a,b|$a.curve == $b.cc})\n",
                "  ->join(" + scen + ", JoinKind.INNER, {a,b|($a.curve == $b.scurve) && ($a.pillar == $b.spillar)})\n",
                "  ->extend(~zz:x|$x.z + $x.dz)\n",
                "  ->extend(~t:x|dateDiff($vd, $x.kd, " + DAYS + ")->toFloat() / 365.0)\n",
                "  ->extend(~y:x|$x.zz * $x.t)\n",
                "  ->extend(over(~[sid, curve], ~t->ascending()), ~[t0:{p,w,r|$p->lag($r).t}, z0:{p,w,r|$p->lag($r).zz},"
                        + " y0:{p,w,r|$p->lag($r).y}, tn:{p,w,r|$p->lead($r).t}, p0:{p,w,r|$p->lag($r).pillar}]);\n",
                "let seg = $kn->filter(x|$x.t0->isNotEmpty())\n",
                "  ->project(~[ss:x|$x.sid, sc:x|$x.curve, interp:x|$x.interp, extrap:x|$x.extrap, kind:x|'I', a:x|$x.t0->toOne(),"
                        + " b:x|$x.t, za:x|$x.z0->toOne(), zb:x|$x.zz, ya:x|$x.y0->toOne(), yb:x|$x.y, sl:x|0.0,"
                        + " pa:x|$x.p0->toOne(), pb:x|$x.pillar, ta:x|0.0])\n",
                "  ->concatenate($kn->filter(x|$x.tn->isEmpty())->project(~[ss:x|$x.sid, sc:x|$x.curve, interp:x|$x.interp,"
                        + " extrap:x|$x.extrap, kind:x|'E', a:x|$x.t, b:x|1000000.0, za:x|$x.zz, zb:x|$x.zz, ya:x|$x.y, yb:x|$x.y,\n",
                "     sl:x|if($x.extrap == 'FLAT_ZERO', |$x.zz, |if($x.interp == 'LINEAR_ZERO',"
                        + " |$x.zz + ($x.t * (($x.zz - $x.z0->toOne()) / ($x.t - $x.t0->toOne()))),"
                        + " |($x.y - $x.y0->toOne()) / ($x.t - $x.t0->toOne()))),"
                        + " pa:x|$x.p0->toOne(), pb:x|$x.pillar, ta:x|$x.t0->toOne()]));\n",
                "let gpts = #>{e::DB.curves}#->join($sids, JoinKind.INNER, {a,b|true})->lateral(t|range(0, 8600)->flatten(~k))\n",
                "  ->project(~[gs:x|$x.sid, gc:x|$x.curve, gkey:x|((($x.sid * 10) + $x.cid) * 100000) + $x.k->toOne(),"
                        + " t:x|$x.k->toOne()->toFloat() / 365.0])\n",
                "  ->join($seg, JoinKind.INNER, {a,b|(((($a.gs == $b.ss) && ($a.gc == $b.sc)) && ($a.t >= $b.a)) && ($a.t <= $b.b))"
                        + " && (($a.t > $b.a) || ($b.a == 0.0))});\n",
                "let grid = $gpts->project(~[gkey:x|$x.gkey, df:x|exp(0.0 - if($x.kind == 'E', |$x.ya + ($x.sl * ($x.t - $x.a)),\n",
                "     |if($x.interp == 'LINEAR_ZERO', |($x.za + (($x.zb - $x.za) * (($x.t - $x.a) / ($x.b - $x.a)))) * $x.t,\n",
                "     |$x.ya + (($x.yb - $x.ya) * (($x.t - $x.a) / ($x.b - $x.a))))))]);\n");
    }

    /** What the curves do not change, once: the term-rate coupons' index dates, the overnight coupons' days, the FRA's
     *  and the deposit's dates. */
    static String libDatesS() {
        return String.join("",
                "let ib0 = $cp->filter(x|$x.kind == 'IBOR')->join(" + INDICES + ", JoinKind.INNER, {a,b|$a.idx == $b.ix})\n",
                adj("ici", "s", "i", "fol"),
                "  ->extend(~v:x|$x.i_fol)\n",
                "  ->extend(~v3:x|adjust($x.v, $x.tenor, " + MONTHS + "))\n",
                adj("ici", "v", "j", "beom"),
                adj("ici", "v3", "m", "fol", "pre", "mf", "eomb"),
                "  ->extend(~mat:x|if(($x.ieom == 1) && ($x.j_beom == 1), |$x.m_eomb, |" + pick("ibdc", "m") + "))\n",
                "  ->project(~[trade:x|$x.st, dir:x|$x.dir, s:x|$x.s, pay:x|$x.pay, dcid:x|$x.dcid, pcid:x|$x.pcid, v:x|$x.v,"
                        + " mat:x|$x.mat, notional:x|$x.notional, rate:x|$x.rate, yf:x|$x.yf]);\n",
                "let oc0 = $cp->filter(x|$x.kind == 'OIS')->join(" + INDICES + ", JoinKind.INNER, {a,b|$a.idx == $b.ix})\n",
                adj("ici", "s", "os", "bk"),
                adj("ici", "e", "oe", "bk", "biz"),
                "  ->extend(~n:x|(($x.oe_bk + 1) - $x.oe_biz) - $x.os_bk)\n",
                "  ->extend(~ilo:x|if($x.lookback == 0, |$x.os_bk + ($x.n - $x.lockout), |$x.os_bk))\n",
                "  ->extend(~ihi:x|$x.os_bk + ($x.n - 1))\n",
                bd("$a.os_bk", "v0"),
                bd("($a.os_bk + ($a.n - $a.lockout))", "vt"),
                "  ->project(~[st:x|$x.st, sl:x|$x.sl, s:x|$x.s, e:x|$x.e, dir:x|$x.dir, pay:x|$x.pay, dcid:x|$x.dcid,"
                        + " pcid:x|$x.pcid, notional:x|$x.notional, rate:x|$x.rate, yf:x|$x.yf, lookback:x|$x.lookback,"
                        + " lockout:x|$x.lockout, os_bk:x|$x.os_bk, n:x|$x.n, ilo:x|$x.ilo, ihi:x|$x.ihi, v0:x|$x.v0, vt:x|$x.vt]);\n",
                "let od0 = $oc0->lateral(t|range(floor($t.ilo->toFloat()), floor($t.ihi->toFloat()) + 1)->flatten(~dd))\n",
                "  ->extend(~di:x|$x.dd->toOne())\n",
                bd("$a.di", "dv"),
                "  ->extend(~i:x|$x.di - $x.os_bk)\n",
                bd("($a.di + 1)", "dn"),
                "  ->extend(~fi:x|($x.os_bk + if($x.i < (($x.n - 1) - $x.lockout), |$x.i, |($x.n - 1) - $x.lockout)) - $x.lookback)\n",
                bd("$a.fi", "fd"),
                bd("($a.fi + 1)", "fn"),
                "  ->project(~[st:x|$x.st, sl:x|$x.sl, s:x|$x.s, pcid:x|$x.pcid, fd:x|$x.fd, fn:x|$x.fn,\n",
                "     al:x|dateDiff(if($x.i == 0, |$x.s, |$x.dv), if(($x.i + 1) == $x.n, |$x.e, |$x.dn), " + DAYS
                        + ")->toFloat() / 360.0,\n",
                "     be:x|dateDiff($x.fd, $x.fn, " + DAYS + ")->toFloat() / 360.0]);\n",
                "let fra0 = #>{e::DB.fras}#->join(" + INDICES + ", JoinKind.INNER, {a,b|$a.fidx == $b.ix})\n",
                "  ->extend(~ccy:x|'EUR')\n",
                DCID,
                adj("ici", "fm", "fz", "fol", "pre", "mf"),
                "  ->extend(~mat:x|" + pick("ibdc", "fz") + ")\n",
                "  ->project(~[trade:x|$x.trade, fv:x|$x.fv, mat:x|$x.mat, k:x|$x.k, notional:x|$x.notional, dir:x|$x.dir,"
                        + " pcid:x|$x.pcid, dcid:x|$x.dcid]);\n",
                "let dep0 = #>{e::DB.deposits}#\n",
                DCID,
                "  ->project(~[trade:x|$x.trade, notional:x|$x.notional, ds:x|$x.ds, de:x|$x.de, k:x|$x.k, dcid:x|$x.dcid]);\n");
    }

    /** Each scenario's coupons, FRA and deposit: the dates above, crossed with the scenarios, then the curves'
     *  lookups keyed by scenario. */
    static String libPriceS() {
        return String.join("",
                "let fx = $cp->filter(x|$x.kind == 'FIXED')->project(~[trade:x|$x.st, dir:x|$x.dir, pay:x|$x.pay,"
                        + " dcid:x|$x.dcid, amount:x|($x.notional * $x.rate) * $x.yf])\n",
                XS,
                "  ->project(~[sid:x|$x.sid, trade:x|$x.trade, dir:x|$x.dir, pay:x|$x.pay, dcid:x|$x.dcid, amount:x|$x.amount]);\n",
                "let ib = $ib0\n", XS,
                dfs("pcid", "v", "qv"),
                dfs("pcid", "mat", "qm"),
                "  ->project(~[sid:x|$x.sid, trade:x|$x.trade, dir:x|$x.dir, pay:x|$x.pay, dcid:x|$x.dcid,\n",
                "     amount:x|($x.notional * (((($x.qv / $x.qm) - 1.0) / (dateDiff($x.v, $x.mat, " + DAYS
                        + ")->toFloat() / 360.0)) + $x.rate)) * $x.yf]);\n",
                "let od = $od0\n", XS,
                dfs("pcid", "fd", "pfd"),
                dfs("pcid", "fn", "pfn"),
                "  ->extend(~g:x|log(1.0 + (((($x.pfd / $x.pfn) - 1.0) / $x.be) * $x.al)))\n",
                "  ->groupBy(~[sid, st, sl, s], ~[gs:x|$x.g:y|$y->plus()]);\n",
                "let os = $oc0\n", XS,
                dfs("pcid", "v0", "p0"),
                dfs("pcid", "vt", "pt"),
                "  ->extend(~tf:x|if($x.lookback == 0, |$x.p0 / $x.pt, |1.0))\n",
                "  ->join($od->project(~[gsid:x|$x.sid, gt:x|$x.st, gl:x|$x.sl, gss:x|$x.s, gs:x|$x.gs]), JoinKind.LEFT,"
                        + " {a,b|((($a.sid == $b.gsid) && ($a.st == $b.gt)) && ($a.sl == $b.gl)) && ($a.s == $b.gss)})\n",
                "  ->project(~[sid:x|$x.sid, trade:x|$x.st, dir:x|$x.dir, pay:x|$x.pay, dcid:x|$x.dcid,\n",
                "     amount:x|($x.notional * (((($x.tf * exp(if($x.gs->isEmpty(), |0.0, |$x.gs->toOne()))) - 1.0) / (dateDiff($x.s,"
                        + " $x.e, " + DAYS + ")->toFloat() / 360.0)) + $x.rate)) * $x.yf]);\n",
                "let cpn = $fx->concatenate($ib)->concatenate($os);\n",
                "let fra = $fra0\n", XS,
                dfs("pcid", "fv", "qv"),
                dfs("pcid", "mat", "qm"),
                dfs("dcid", "fv", "qd"),
                "  ->extend(~tt:x|dateDiff($x.fv, $x.mat, " + DAYS + ")->toFloat() / 360.0)\n",
                "  ->extend(~ff:x|(($x.qv / $x.qm) - 1.0) / $x.tt)\n",
                "  ->project(~[sid:x|$x.sid, trade:x|$x.trade, pv:x|(((($x.notional * $x.dir->toFloat()) * ($x.ff - $x.k))"
                        + " * $x.tt) / (1.0 + ($x.ff * $x.tt))) * $x.qd]);\n",
                "let dep = $dep0\n", XS,
                dfs("dcid", "ds", "qs"),
                dfs("dcid", "de", "qe"),
                "  ->project(~[sid:x|$x.sid, trade:x|$x.trade, pv:x|($x.notional * ((1.0 + ($x.k * (dateDiff($x.ds, $x.de, "
                        + DAYS + ")->toFloat() / 360.0))) * $x.qe)) - ($x.notional * $x.qs)]);\n");
    }

    /** The book's NPVs under every scenario, in one query. */
    static String riskQuery() {
        return "{|" + libCal() + libLegs() + libCurveS("") + libDatesS() + libPriceS()
                + "$cpn->filter(x|$x.pay > $vd)\n" + dfs("dcid", "pay", "pd")
                + "  ->project(~[sid:x|$x.sid, trade:x|$x.trade, pv:x|($x.dir->toFloat() * $x.amount) * $x.pd])\n"
                + "  ->concatenate($fra)->concatenate($dep)\n"
                + "  ->groupBy(~[sid, trade], ~[npv:x|$x.pv:y|$y->plus()])->sort([~sid->ascending(), ~trade->ascending()]);}";
    }

    /** Join the sensitivity grid on (the left's curve-number column, the left's date column): one row for each knot the
     *  day's log discount factor moves with, bringing the knot's curve, its pillar and the derivative as p_cv, p_pl,
     *  p_s. */
    static String sens(String cid, String date, String p) {
        return "  ->extend(~" + p + "_key:x|($x." + cid + " * 100000) + dateDiff(%2026-12-21, $x." + date + ", " + DAYS + "))\n"
                + "  ->join($sg->project(~[" + p + "_k:x|$x.skey, " + p + "_cv:x|$x.scv, " + p + "_pl:x|$x.sp, " + p
                + "_s:x|$x.s]), JoinKind.INNER, {a,b|$a." + p + "_key == $b." + p + "_k})\n";
    }

    /** A sensitivity row: the trade, the knot, the factor times the knot's derivative. */
    static String row(String factor, String p) {
        return "  ->project(~[trade:x|$x.trade, cv:x|$x." + p + "_cv, pl:x|$x." + p + "_pl, d:x|(" + factor + ") * $x." + p
                + "_s])";
    }

    /** Exact deltas by the chain rule, as rows: every discount factor a price reads moves with at most two knots
     *  (three after the last knot with a flat forward), so each lookup becomes at most two sensitivity rows, and a
     *  trade's delta to a knot is their sum. */
    static String libDelta() {
        String a = "if($x.kind == 'E', |if($x.extrap == 'FLAT_ZERO', |0.0, |if($x.interp == 'LINEAR_ZERO',"
                + " |0.0 - (($x.t - $x.a) * ($x.a / ($x.a - $x.ta))), |0.0 - (($x.t - $x.a) * ($x.ta / ($x.a - $x.ta))))),"
                + " |if($x.interp == 'LINEAR_ZERO', |(1.0 - (($x.t - $x.a) / ($x.b - $x.a))) * $x.t,"
                + " |$x.a * (1.0 - (($x.t - $x.a) / ($x.b - $x.a)))))";
        String b = "if($x.kind == 'E', |if($x.extrap == 'FLAT_ZERO', |$x.t, |if($x.interp == 'LINEAR_ZERO',"
                + " |$x.a + (($x.t - $x.a) * (1.0 + ($x.a / ($x.a - $x.ta)))), |$x.a + (($x.t - $x.a) * ($x.a / ($x.a - $x.ta))))),"
                + " |if($x.interp == 'LINEAR_ZERO', |(($x.t - $x.a) / ($x.b - $x.a)) * $x.t, |$x.b * (($x.t - $x.a) / ($x.b - $x.a))))";
        return String.join("",
                // the sensitivity grid: the derivative of each day's -log(discount factor) by each knot's zero rate
                "let sg = $gpts->project(~[skey:x|$x.gkey, scv:x|$x.gc, sp:x|$x.pa, s:x|" + a + "])\n",
                "  ->concatenate($gpts->project(~[skey:x|$x.gkey, scv:x|$x.gc, sp:x|$x.pb, s:x|" + b + "]))\n",
                "  ->filter(x|$x.s != 0.0);\n",
                // fixed coupons: the payment's discount factor
                "let dfx = $cp->filter(x|($x.kind == 'FIXED') && ($x.pay > $vd))\n",
                "  ->project(~[trade:x|$x.st, dir:x|$x.dir, pay:x|$x.pay, dcid:x|$x.dcid, amount:x|($x.notional * $x.rate) * $x.yf])\n",
                df("dcid", "pay", "pd"),
                sens("dcid", "pay", "w"),
                row("0.0 - (($x.dir->toFloat() * $x.amount) * $x.pd)", "w"), ";\n",
                // term-rate coupons: the forward's two factors on the index's curve, the payment's on the discount curve
                "let dib = $ib0->filter(x|$x.pay > $vd)\n",
                df("pcid", "v", "qv"), df("pcid", "mat", "qm"), df("dcid", "pay", "pd"),
                "  ->extend(~tau:x|dateDiff($x.v, $x.mat, " + DAYS + ")->toFloat() / 360.0)\n",
                "  ->extend(~pv:x|($x.dir->toFloat() * (($x.notional * (((($x.qv / $x.qm) - 1.0) / $x.tau) + $x.rate)) * $x.yf))"
                        + " * $x.pd)\n",
                "  ->extend(~kk:x|((($x.dir->toFloat() * $x.notional) * $x.yf) * $x.pd) * (($x.qv / $x.qm) / $x.tau));\n",
                "let dibr = $dib\n", sens("pcid", "v", "w"), row("0.0 - $x.kk", "w"), "\n",
                "  ->concatenate($dib\n", sens("pcid", "mat", "w"), row("$x.kk", "w"), ")\n",
                "  ->concatenate($dib\n", sens("dcid", "pay", "w"), row("0.0 - $x.pv", "w"), ");\n",
                // overnight coupons: each day's weight u, the derivative of its log growth by the log of its two
                // factors' ratio; the compounded factor C; M = dir N yf P(pay) C / tau
                "let dod = $od0\n",
                df("pcid", "fd", "pfd"), df("pcid", "fn", "pfn"),
                "  ->extend(~f:x|(($x.pfd / $x.pfn) - 1.0) / $x.be)\n",
                "  ->extend(~g:x|log(1.0 + ($x.f * $x.al)))\n",
                "  ->extend(~u:x|(($x.al / (1.0 + ($x.f * $x.al))) * ($x.pfd / $x.pfn)) / $x.be);\n",
                "let dgs = $dod->groupBy(~[st, sl, s], ~[gs:x|$x.g:y|$y->plus()]);\n",
                "let dgr = $dod\n", sens("pcid", "fd", "w"),
                "  ->project(~[st:x|$x.st, sl:x|$x.sl, s:x|$x.s, cv:x|$x.w_cv, pl:x|$x.w_pl, gd:x|0.0 - ($x.u * $x.w_s)])\n",
                "  ->concatenate($dod\n", sens("pcid", "fn", "w"),
                "  ->project(~[st:x|$x.st, sl:x|$x.sl, s:x|$x.s, cv:x|$x.w_cv, pl:x|$x.w_pl, gd:x|$x.u * $x.w_s]))\n",
                "  ->groupBy(~[st, sl, s, cv, pl], ~[gg:x|$x.gd:y|$y->plus()]);\n",
                "let doc = $oc0->filter(x|$x.pay > $vd)\n",
                df("pcid", "v0", "p0"), df("pcid", "vt", "pt"), df("dcid", "pay", "pd"),
                "  ->extend(~tf:x|if($x.lookback == 0, |$x.p0 / $x.pt, |1.0))\n",
                "  ->join($dgs->project(~[gt:x|$x.st, gl:x|$x.sl, gss:x|$x.s, gs:x|$x.gs]), JoinKind.LEFT,"
                        + " {a,b|(($a.st == $b.gt) && ($a.sl == $b.gl)) && ($a.s == $b.gss)})\n",
                "  ->extend(~cc:x|$x.tf * exp(if($x.gs->isEmpty(), |0.0, |$x.gs->toOne())))\n",
                "  ->extend(~tc:x|dateDiff($x.s, $x.e, " + DAYS + ")->toFloat() / 360.0)\n",
                "  ->extend(~pv:x|($x.dir->toFloat() * (($x.notional * ((($x.cc - 1.0) / $x.tc) + $x.rate)) * $x.yf)) * $x.pd)\n",
                "  ->extend(~mm:x|(((($x.dir->toFloat() * $x.notional) * $x.yf) * $x.pd) * $x.cc) / $x.tc)\n",
                "  ->project(~[trade:x|$x.st, st:x|$x.st, sl:x|$x.sl, s:x|$x.s, lookback:x|$x.lookback, pcid:x|$x.pcid,"
                        + " dcid:x|$x.dcid, v0:x|$x.v0, vt:x|$x.vt, pay:x|$x.pay, pv:x|$x.pv, mm:x|$x.mm]);\n",
                "let dosr = $doc->join($dgr->project(~[ht:x|$x.st, hl:x|$x.sl, hs:x|$x.s, h_cv:x|$x.cv, h_pl:x|$x.pl,"
                        + " h_s:x|$x.gg]), JoinKind.INNER, {a,b|(($a.st == $b.ht) && ($a.sl == $b.hl)) && ($a.s == $b.hs)})\n",
                row("$x.mm", "h"), "\n",
                "  ->concatenate($doc->filter(x|$x.lookback == 0)\n", sens("pcid", "v0", "w"), row("0.0 - $x.mm", "w"), ")\n",
                "  ->concatenate($doc->filter(x|$x.lookback == 0)\n", sens("pcid", "vt", "w"), row("$x.mm", "w"), ")\n",
                "  ->concatenate($doc\n", sens("dcid", "pay", "w"), row("0.0 - $x.pv", "w"), ");\n",
                // the FRA: X = qv / qm - 1; dPV/dX = N dir qd (1 + k tt) / (1 + X)^2
                "let dfra = $fra0\n",
                df("pcid", "fv", "qv"), df("pcid", "mat", "qm"), df("dcid", "fv", "qd"),
                "  ->extend(~tt:x|dateDiff($x.fv, $x.mat, " + DAYS + ")->toFloat() / 360.0)\n",
                "  ->extend(~ff:x|(($x.qv / $x.qm) - 1.0) / $x.tt)\n",
                "  ->extend(~pv:x|(((($x.notional * $x.dir->toFloat()) * ($x.ff - $x.k)) * $x.tt) / (1.0 + ($x.ff * $x.tt))) * $x.qd)\n",
                "  ->extend(~kk:x|((($x.notional * $x.dir->toFloat()) * $x.qd) * (1.0 + ($x.k * $x.tt))) * ($x.qm / $x.qv));\n",
                "let dfrar = $dfra\n", sens("pcid", "fv", "w"), row("0.0 - $x.kk", "w"), "\n",
                "  ->concatenate($dfra\n", sens("pcid", "mat", "w"), row("$x.kk", "w"), ")\n",
                "  ->concatenate($dfra\n", sens("dcid", "fv", "w"), row("0.0 - $x.pv", "w"), ");\n",
                // the deposit: its two flows
                "let ddep = $dep0\n",
                df("dcid", "ds", "qs"), df("dcid", "de", "qe"),
                "  ->extend(~ae:x|($x.notional * (1.0 + ($x.k * (dateDiff($x.ds, $x.de, " + DAYS
                        + ")->toFloat() / 360.0)))) * $x.qe)\n",
                "  ->extend(~bs:x|$x.notional * $x.qs);\n",
                "let ddepr = $ddep\n", sens("dcid", "de", "w"), row("0.0 - $x.ae", "w"), "\n",
                "  ->concatenate($ddep\n", sens("dcid", "ds", "w"), row("$x.bs", "w"), ");\n");
    }

    /** Every trade's exact delta to every knot it moves with, the base curves (scenario 0, no shift). */
    static String deltaQuery() {
        return "{|" + libCal() + libLegs() + libCurveS("->filter(x|$x.sid == 0)") + libDatesS() + libDelta()
                + "$dfx->concatenate($dibr)->concatenate($dosr)->concatenate($dfrar)->concatenate($ddepr)\n"
                + "  ->groupBy(~[trade, cv, pl], ~[delta:x|$x.d:y|$y->plus()])"
                + "->sort([~trade->ascending(), ~cv->ascending(), ~pl->ascending()]);}";
    }

    record RiskPlans(ExecutionPlan scenarios, ExecutionPlan deltas, ExecutionPlan npv) {
    }

    static RiskPlans riskPlans(TestBackend backend) {
        String model = STORE + """
                ###Connection
                RelationalDatabaseConnection e::Conn
                {
                  store: e::DB;
                  %s
                }
                ###Runtime
                Runtime e::RT { mappings: [ ]; connections: [ e::DB: [ c: e::Conn ] ]; }
                """.formatted(backend.connectionBody());
        com.legend.compiler.element.ModelContext ctx = Compiler.compileModel(model);
        return new RiskPlans(Compiler.query(ctx, riskQuery()).executionPlan("e::RT"),
                Compiler.query(ctx, deltaQuery()).executionPlan("e::RT"),
                Compiler.query(ctx, npvQuery()).executionPlan("e::RT"));
    }

    static void loadScen(Fixture f) throws Exception {
        f.execute("DELETE FROM scen");
        for (String line : Files.readAllLines(dir().resolve("risk_scen.sql"))) {
            String st = line.trim();
            if (!st.isEmpty()) {
                f.execute(st.substring(0, st.length() - 1));
            }
        }
    }

    /** QuantLib's scenario NPVs: sid|trade to NPV. */
    static Map<String, Double> scenRefs() throws Exception {
        Map<String, Double> m = new HashMap<>();
        for (String l : Files.readAllLines(dir().resolve("risk_expected.txt"))) {
            if (!l.isBlank()) {
                String[] p = l.split(",");
                m.put(p[0] + "|" + p[1], Double.parseDouble(p[2]));
            }
        }
        return m;
    }

    /** QuantLib's deltas under one curve set-up: trade|curve|pillar to delta. */
    static Map<String, Double> deltaRefs(String interp, String extrap) throws Exception {
        Map<String, Double> m = new LinkedHashMap<>();
        for (String l : Files.readAllLines(dir().resolve("risk_deltas.txt"))) {
            String[] p = l.split(",");
            if (p.length == 6 && p[0].equals(interp) && p[1].equals(extrap)) {
                m.put(p[2] + "|" + p[3] + "|" + p[4], Double.parseDouble(p[5]));
            }
        }
        return m;
    }

    static final String[] CURVE_NAMES = {"EUR_D", "EUR_3M", "USD_D"};
    static final String[] PILLARS = {"1W", "1M", "3M", "6M", "1Y", "2Y", "3Y", "5Y", "7Y", "10Y", "15Y", "20Y"};

    /** A scenario answer as sid|trade to NPV. */
    static Map<String, Double> scenNpvs(String csv) {
        Map<String, Double> out = new HashMap<>();
        for (String[] r : rows(csv)) {
            out.put(r[0] + "|" + r[1], Double.parseDouble(r[2]));
        }
        return out;
    }

    /** A delta answer as trade|curve|pillar to delta. */
    static Map<String, Double> deltas(String csv) {
        Map<String, Double> out = new HashMap<>();
        for (String[] r : rows(csv)) {
            out.put(r[0] + "|" + r[1] + "|" + r[2], Double.parseDouble(r[3]));
        }
        return out;
    }

    /** How two sets of deltas differ: the worst absolute difference, and the worst relative to the trade's largest delta
     *  (zero where one side has no row). */
    static String deltaDiff(Map<String, Double> lite, Map<String, Double> ref) {
        Map<String, Double> scale = new HashMap<>();
        for (Map.Entry<String, Double> e : ref.entrySet()) {
            scale.merge(e.getKey().split("\\|")[0], Math.abs(e.getValue()), Math::max);
        }
        double worstAbs = 0;
        double worstRel = 0;
        String where = "";
        int n = 0;
        java.util.Set<String> keys = new java.util.HashSet<>(ref.keySet());
        keys.addAll(lite.keySet());
        for (String k : keys) {
            double a = lite.getOrDefault(k, 0.0);
            double b = ref.getOrDefault(k, 0.0);
            double s = Math.max(1.0, scale.getOrDefault(k.split("\\|")[0], 1.0));
            double d = Math.abs(a - b);
            n++;
            if (d / s > worstRel) {
                worstRel = d / s;
                where = k + " (lite " + a + ", reference " + b + ")";
            }
            worstAbs = Math.max(worstAbs, d);
        }
        return String.format(Locale.ROOT, "%d deltas, worst |diff| %.2e, worst relative to the trade's largest delta %.1e at %s",
                n, worstAbs, worstRel, where);
    }

    /** The risk spike on DuckDB, the base book: every scenario's NPVs against QuantLib; lite's own 1bp central
     *  differences against QuantLib's; the exact deltas under all four curve set-ups against QuantLib's
     *  Richardson-improved central differences; and the times. */
    static void risk() throws Exception {
        TestBackend duck = TestBackends.platform();
        String label = "SPIKE RISK " + duck.type();
        RiskPlans p = riskPlans(duck);
        System.out.printf(Locale.ROOT, "%s: scenarios SQL %d chars; deltas SQL %d chars; one NPV SQL %d chars%n", label,
                p.scenarios().answerSql().statement().length(), p.deltas().answerSql().statement().length(),
                p.npv().answerSql().statement().length());
        Map<String, Double> refs = scenRefs();
        try (Sessions.Session c = duck.openSession(); Fixture f = Fixture.on(c, duck.type())) {
            setUp(f, duck.type());
            loadScen(f);
            setCurves(f, "LINEAR_ZERO", "FLAT_FWD");
            Timed one = time(p.npv(), c, 3);
            Timed sc;
            try {
                sc = time(p.scenarios(), c, 3);
            } catch (Throwable t) {
                System.out.println(label + ": SCENARIOS REFUSED: " + String.valueOf(t).lines().findFirst().orElse(""));
                throw t;
            }
            Map<String, Double> got = scenNpvs(sc.csv());
            double worst = 0;
            String where = "";
            int n = 0;
            for (Map.Entry<String, Double> e : refs.entrySet()) {
                Double v = got.get(e.getKey());
                double d = v == null ? Double.POSITIVE_INFINITY : Math.abs(v - e.getValue());
                n++;
                if (d > worst) {
                    worst = d;
                    where = e.getKey();
                }
            }
            System.out.printf(Locale.ROOT, "%s: %d scenarios x 9 trades in one query: best %.1f ms (one NPV: %.1f ms); %d"
                    + " NPVs against QuantLib (lite rows %d), worst |diff| %.2e at %s%n", label, refs.size() / 9, sc.ms(),
                    one.ms(), n, got.size(), worst, where);
            // lite's own 1bp central differences, against QuantLib's at the same bump and its Richardson deltas
            Map<String, Double> bumpLite = new HashMap<>();
            Map<String, Double> bumpQl = new HashMap<>();
            Map<String, Double> oneSided = new HashMap<>();
            for (int ci = 0; ci < 3; ci++) {
                for (int pi = 0; pi < 12; pi++) {
                    int up = 1 + 2 * (ci * 12 + pi);
                    for (int t : new int[] {1, 2, 3, 4, 5, 6, 7, 20, 30}) {
                        String k = t + "|" + CURVE_NAMES[ci] + "|" + PILLARS[pi];
                        bumpLite.put(k, (got.get(up + "|" + t) - got.get((up + 1) + "|" + t)) / 2e-4);
                        bumpQl.put(k, (refs.get(up + "|" + t) - refs.get((up + 1) + "|" + t)) / 2e-4);
                        oneSided.put(k, (got.get(up + "|" + t) - got.get("0|" + t)) / 1e-4);
                    }
                }
            }
            Map<String, Double> rich = deltaRefs("LINEAR_ZERO", "FLAT_FWD");
            System.out.println(label + ": lite's 1bp central bumps against QuantLib's 1bp central bumps: "
                    + deltaDiff(bumpLite, bumpQl));
            System.out.println(label + ": lite's 1bp central bumps against QuantLib's exact-ish deltas (Richardson): "
                    + deltaDiff(bumpLite, rich));
            System.out.println(label + ": lite's 1bp one-sided bumps against QuantLib's exact-ish deltas: "
                    + deltaDiff(oneSided, rich));
            // exact deltas, four curve set-ups
            for (String[] cfg : CONFIGS) {
                setCurves(f, cfg[0], cfg[1]);
                Timed d;
                try {
                    d = time(p.deltas(), c, 3);
                } catch (Throwable t) {
                    System.out.println(label + ": DELTAS REFUSED: " + String.valueOf(t).lines().findFirst().orElse(""));
                    throw t;
                }
                Timed base = time(p.npv(), c, 3);
                System.out.printf(Locale.ROOT, "%s %s/%s: exact deltas best %.1f ms (one NPV %.1f ms); %s%n", label, cfg[0],
                        cfg[1], d.ms(), base.ms(), deltaDiff(deltas(d.csv()), deltaRefs(cfg[0], cfg[1])));
            }
        }
    }

