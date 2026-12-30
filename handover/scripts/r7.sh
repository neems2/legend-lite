S=/tmp/claude-0/s/873238964811/scratchpad; cd /home/user/ll2; export PATH=$PATH:/root/.local/bin
bazel run --jobs=4 //engine-client:update_generated > $S/g1.log 2>&1; bazel run --jobs=4 //python:update_generated > $S/g2.log 2>&1; git status --short
$S/lib.sh 12
$S/local.sh //core:guardrails //core:census //core:core_tests_planner //core:core_tests_server //engine-client:snowflake_commands_test //engine-client:deployment_cases_test //engine-client:warehouse_deployment_test //engine-client:server_deployment_test //python:deployment_test //python:deployment_snowflake_test //python:queries_test //python:ty_test //python:ruff_test //datacube:typecheck_test //core:update_generated_4_test | grep -v PIN
grep -E "FAILED|TIMEOUT|no such target" $S/loc.log | cut -c1-120
bazel test --jobs=4 --local_test_jobs=3 --keep_going --test_output=errors --strategy=TestRunner=standalone --run_under="$S/as_unprivileged.sh ubuntu" //core:history_loads_postgres_test //python:deployment_postgres_test > $S/pg.log 2>&1; grep -E "=>|PASSED|FAILED|TIMEOUT|Error:" $S/pg.log | cut -c1-350 | head -40
