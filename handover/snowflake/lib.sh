export PATH=$PATH:/root/.local/bin; cd /home/user/step1
bazel build --lockfile_mode=error --jobs=3 --curses=no --show_progress_rate_limit=60 //native:compiler > /tmp/claude-0/s/062577429011/scratchpad/lib.log 2>&1; r=$?
grep -E "error:|ERROR" /tmp/claude-0/s/062577429011/scratchpad/lib.log | head; [ $r = 0 ] && cp -fL bazel-bin/native/libcompiler.so /tmp/claude-0/s/062577429011/scratchpad/libs1c.so; echo lib $r
