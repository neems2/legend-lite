#!/bin/bash
cd /tmp/claude-0/s/873238964811/scratchpad/story
export LITE_PY=/home/user/ll2/python LEGEND_LITE_LIBRARY=/tmp/claude-0/s/873238964811/scratchpad/${LIB:-lib6}.so
exec ../venv/bin/python "$@"
