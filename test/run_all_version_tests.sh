#!/bin/bash
# Runs the test suite against every supported sqlg version and reports each.
#
# With SQLG_TEST_HOST set the tests run on PostgreSQL, in a throwaway database
# per version that the test fixture creates and drops. Without it they run on
# in-memory H2, which says nothing about PostgreSQL.
#
# Exit status is 0 only if every version passes.

VERSIONS="3.1.6 3.1.1 3.0.4 3.0.1 2.1.6"

cd "$(dirname "$0")/.." || exit 1

if [ -n "$SQLG_TEST_HOST" ]; then
  echo "Target: PostgreSQL at $SQLG_TEST_HOST:${SQLG_TEST_PORT:-5432}"
else
  echo "Target: in-memory H2. PostgreSQL was NOT tested."
fi

results=""
status=0
for v in $VERSIONS; do
  echo
  echo "===== sqlg $v ====="
  if lein with-profile "+lib-$v" test; then
    results="$results$v PASS\n"
  else
    results="$results$v FAIL\n"
    status=1
  fi
done

echo
echo "===== Summary ====="
printf "$results"
if [ -z "$SQLG_TEST_HOST" ]; then
  echo "These results are for in-memory H2 only. PostgreSQL was NOT tested."
  echo "Set SQLG_TEST_HOST and SQLG_TEST_USER to test on PostgreSQL."
fi
exit $status
