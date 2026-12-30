# run.sh <lib> <tree> <folder> [script]
cd /tmp/claude-0/s/062577429011/scratchpad/dates
env LEGEND_LITE_TYPED_ANSWERS=$2/engine-client/test/fixtures/typed-answers.json PYTHONPATH=$2/python:$2/python/tests LEGEND_LITE_LIBRARY=/tmp/claude-0/s/062577429011/scratchpad/$1 ../venv/bin/python -W ignore ${4:-probe.py} $3
