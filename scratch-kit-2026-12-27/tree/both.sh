#!/usr/bin/env bash
# both.sh <picked file> <models dir> <classes a> <classes b> <root>: for each model, both builds' trees of the functions that differ, compared
S=/tmp/claude-0/s/042001204567/scratchpad/s6; cd $S/tree
while IFS=$'\t' read -r m f; do
( $S/tree/tree.sh $3 $5 $S/tree/A/$m $2/$m.pure $f; $S/tree/tree.sh $4 $5 $S/tree/B/$m $2/$m.pure $f ) > /dev/null 2>&1
for t in A/$m/*.txt; do g=B/$m/$(basename $t); echo "== $m $(basename $t .txt)"; diff -b $t $g | cut -c1-230 | head -${6:-14}; done
done < $1
