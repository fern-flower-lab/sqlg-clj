#!/bin/bash
# Shows what happens to a database created by sqlg 3.0.1 (what sqlg-clj 0.1.0
# shipped) when it is opened by the default sqlg, and whether 3.0.1 can still
# use it afterwards.
#
# It needs a server database: point it at an EMPTY database you are happy to
# throw away. An H2 file database cannot be used, because the H2 versions that
# sqlg 3.0.1 and the default sqlg bring cannot read each other's files.
#   UPGRADE_URL=jdbc:postgresql://localhost:5432/scratch UPGRADE_USER=me UPGRADE_PASS= test/upgrade_check.sh

cd "$(dirname "$0")/.." || exit 1

if [ -z "$UPGRADE_URL" ] || [ -z "$UPGRADE_USER" ]; then
  echo "Set UPGRADE_URL and UPGRADE_USER (and UPGRADE_PASS) to an empty, disposable database." >&2
  exit 2
fi

run() { # run <profile-args> <script> <extra-arg>
  lein with-profile "$1" run -m clojure.main "$2" "$UPGRADE_URL" "$UPGRADE_USER" "$UPGRADE_PASS" $3 2>&1 | grep '^RESULT:'
}

echo "== 1. create with sqlg 3.0.1"
run "+dev,+lib-3.0.1" test/upgrade/create.clj
echo "== 2. open with the default sqlg"
run "+dev" test/upgrade/open.clj upgraded
echo "== 3. open again with sqlg 3.0.1"
run "+dev,+lib-3.0.1" test/upgrade/open.clj downgraded
