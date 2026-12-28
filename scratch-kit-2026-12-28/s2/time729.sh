S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench
$B/jvmbuild.sh m729 ad488012e0d6c188a2a98b70d0a90b8f9d6c11ba; $B/jvmbuild.sh h729 d98bbd818074a328f2276c10d327b353295cd0b4
$B/plain.sh m729 ad488012e0d6c188a2a98b70d0a90b8f9d6c11ba lite engine; $B/plain.sh h729 d98bbd818074a328f2276c10d327b353295cd0b4 lite engine
export PATH=/root/.local/bin:$PATH; cd /home/user/legend-lite; bazel shutdown; git branch --show-current
$B/perf.sh m729 h729 12 3
