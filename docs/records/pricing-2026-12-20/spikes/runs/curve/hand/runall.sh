#!/bin/bash
# Interleaved timings, one thread, 100k quote sets: numpy's floor and the hand-written variants, twice over.
P=/tmp/claude-0/s/192911261376/scratchpad/venv2/bin/python
NP=/tmp/claude-0/s/192911261376/scratchpad/pr404-wt/docs/records/pricing-2026-12-20/spikes/scripts/curve_np_floor.py
for pass in 1 2; do
  OMP_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 $P -I $NP 100000 LINEAR_ZERO
  for v in "$@"; do $P -I bench.py $v 100000 1 3 | head -1; done
done
