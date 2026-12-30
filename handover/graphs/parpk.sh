# par.sh from to jobs module.Class
cd /tmp/claude-0/s/062577429011/scratchpad; f=$1; t=$2; j=$3; M=${4:-test_graphs.OnFiles}; n=$(( (t-f+j-1)/j )); rm -f gp_*.log
for ((k=0;k<j;k++)); do a=$((f+k*n)); b=$((a+n)); ((b>t)) && b=$t; timeout ${T:-560} bash gpk.sh "$a,$b" $M > gp_$k.log 2>&1 & done; wait
for ((k=0;k<j;k++)); do grep -vE "^  File|^    " gp_$k.log | cut -c1-420 | head -${L:-45}; done
