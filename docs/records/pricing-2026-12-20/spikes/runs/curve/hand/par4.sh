#!/bin/bash
# Four processes at once, each 25k quote sets on one thread: numpy's floor, then DuckDB (lean6n), then DuckDB (lean6m).
P=/tmp/claude-0/s/192911261376/scratchpad/venv2/bin/python
NP=/tmp/claude-0/s/192911261376/scratchpad/pr404-wt/docs/records/pricing-2026-12-20/spikes/scripts/curve_np_floor.py
echo "numpy x4:"; for i in 1 2 3 4; do OMP_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 $P -I $NP 25000 LINEAR_ZERO | cut -c1-80 & done; wait
for v in lean6n lean6m; do echo "$v x4:"; for i in 1 2 3 4; do $P -I bench.py $v 25000 1 3 | head -1 | cut -c1-95 & done; wait; done
