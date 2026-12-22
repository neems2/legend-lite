    /** The risk spike at scale on one DuckDB: the scaled book (copy 0 is the base book, checked against QuantLib)
     *  under every scenario in one query, and its exact deltas, at growing sizes. SPIKE_SCEN limits the scenarios to the
     *  first n (sid < n). */
    static void riskScale() throws Exception {
        TestBackend duck = TestBackends.platform();
        String label = "SPIKE RISK SCALE " + duck.type();
        RiskPlans p = riskPlans(duck);
        Map<String, Double> refs = scenRefs();
        Map<String, Double> drefs = deltaRefs("LINEAR_ZERO", "FLAT_FWD");
        String limit = System.getenv("SPIKE_SCEN");
        int copies = copies();
        try (Sessions.Session c = duck.openSession(); Fixture f = Fixture.on(c, duck.type())) {
            f.execute("SET memory_limit = '12GB'");
            f.execute("SET max_temp_directory_size = '8GB'");
            setUp(f, duck.type());
            loadScen(f);
            if (limit != null) {
                f.execute("DELETE FROM scen WHERE \"sid\" >= " + Integer.parseInt(limit));
            }
            int nScen;
            try (Fixture.Read r = f.read("SELECT COUNT(DISTINCT \"sid\") FROM scen")) {
                nScen = ((Number) r.rows().get(0).get(0)).intValue();
            }
            setCurves(f, "LINEAR_ZERO", "FLAT_FWD");
            for (int n : new int[] {1, Math.max(1, copies / 100), Math.max(1, copies / 10), copies}) {
                book(f, duck.type(), n, 1, 0);
                Timed one = time(p.npv(), c, 1);
                int swaps = npvs(one.csv()).size() - 2;
                Timed d = time(p.deltas(), c, 1);
                Map<String, Double> dl = deltas(d.csv());
                Map<String, Double> d0 = new HashMap<>();
                for (Map.Entry<String, Double> e : dl.entrySet()) {
                    if (drefs.containsKey(e.getKey())) {
                        d0.put(e.getKey(), e.getValue());
                    }
                }
                System.out.printf(Locale.ROOT, "%s %d swaps: one NPV %.0f ms; exact deltas %.0f ms (%d rows), copy 0 against"
                        + " QuantLib: %s%n", label, swaps, one.ms(), d.ms(), dl.size(), deltaDiff(d0, drefs));
                Timed sc;
                try {
                    sc = time(p.scenarios(), c, 1);
                } catch (Throwable t) {
                    System.out.println(label + " " + swaps + " swaps: SCENARIOS FAILED: "
                            + String.valueOf(t).lines().findFirst().orElse(""));
                    continue;
                }
                Map<String, Double> got = scenNpvs(sc.csv());
                double worst = 0;
                int checked = 0;
                for (Map.Entry<String, Double> e : refs.entrySet()) {
                    Double v = got.get(e.getKey());
                    if (Integer.parseInt(e.getKey().split("\\|")[0]) < nScen) {
                        checked++;
                        worst = Math.max(worst, v == null ? Double.POSITIVE_INFINITY : Math.abs(v - e.getValue()));
                    }
                }
                System.out.printf(Locale.ROOT, "%s %d swaps x %d scenarios = %d repricings: %.0f ms, %.2f us a repricing (one"
                        + " NPV: %.2f us a swap); copy 0: %d NPVs against QuantLib, worst |diff| %.2e%n", label, swaps, nScen,
                        (long) swaps * nScen, sc.ms(), sc.ms() * 1000 / ((double) swaps * nScen), one.ms() * 1000 / swaps,
                        checked, worst);
            }
        }
    }

