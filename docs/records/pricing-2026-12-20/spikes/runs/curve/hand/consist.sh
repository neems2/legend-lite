#!/bin/bash
# The four-core and 400k comparisons, on this machine, after the main table.
P=/tmp/claude-0/s/192911261376/scratchpad/venv2/bin/python
NP=/tmp/claude-0/s/192911261376/scratchpad/pr404-wt/docs/records/pricing-2026-12-20/spikes/scripts/curve_np_floor.py
H=/tmp/claude-0/s/192911261376/scratchpad/spikes/curve/hand
cd $H
$P -I bench.py lite 25000 4 1 | head -1
$P -I bench.py lite 400000 4 1 | head -1
echo "== alone, 25k, 1 thread"
OMP_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 $P -I $NP 25000 LINEAR_ZERO | cut -c1-100
for v in lean6n unrolled; do $P -I bench.py $v 25000 1 3 | head -1; done
echo "== 4 at once, 25k each, 1 thread each"
echo "numpy x4:"; for i in 1 2 3 4; do OMP_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 $P -I $NP 25000 LINEAR_ZERO | cut -c1-80 & done; wait
for v in lean6n unrolled; do echo "$v x4:"; for i in 1 2 3 4; do $P -I bench.py $v 25000 1 3 | head -1 | cut -c1-150 & done; wait; done
echo "== 4 at once, 100k each, 1 thread each"
echo "numpy x4:"; for i in 1 2 3 4; do OMP_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 $P -I $NP 100000 LINEAR_ZERO | cut -c1-80 & done; wait
echo "lean6n x4:"; for i in 1 2 3 4; do $P -I bench.py lean6n 100000 1 2 | head -1 | cut -c1-150 & done; wait
echo "== unrolled, 100k"
$P -I bench.py unrolled 100000 1 3
$P -I bench.py unrolled 100000 4 3 | head -1
$P -I bench.py unrolled_g 100000 1 2 | head -1
echo "== 400k"
OMP_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 $P -I $NP 400000 LINEAR_ZERO | cut -c1-100
$P -I bench.py unrolled 400000 1 2 | head -1
$P -I bench.py unrolled 400000 4 2 | head -1
$P -I bench.py lean6n 400000 4 2 | head -1
$P -I bench.py lean6n 400000 1 1 | head -1
echo done
