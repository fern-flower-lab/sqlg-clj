# Changelog

## 0.2.0

### Breaking

- **Dialects are no longer bundled.** The library depends on `sqlg-core` and
  `sqlg-c3p0` only. Add the dialect for your database; see the README.
- **Default sqlg is 3.1.6** (was 3.0.1). Projects that must stay on an older
  sqlg pin `sqlg-core`, `sqlg-c3p0` and the dialect themselves.
- **`with-transaction` rethrows.** It used to catch every error, roll back and
  return `nil`. It now rolls back and rethrows, and on success returns the
  value of its body.
- **Keyword property values are not converted.** `data/add-E` and
  `core/property` with several key/value pairs used to turn keyword values
  into strings. Values now reach sqlg untouched, and sqlg rejects keywords.
- **`db-config` credentials.** A configuration without a username or password
  is rejected before the graph opens, with an error naming the missing key.
- **`select->clj` returns Clojure maps.** Rows used to be `java.util.HashMap`
  instances with keyword keys; they are now immutable Clojure maps.
- **Tests:** `SQLG_TEST_DB` is now the name prefix of throwaway databases, not
  the database the tests use. `test/setup_test_db.sh` is removed.

### Fixed

- `__` expanded into a namespace that does not exist, so every use failed to
  compile.
- `data/add-V` with key/value pairs always threw `ClassCastException`.
- `core/properties` threw `ArityException` with two or more keys.
- `core/select` and `anon/__select` with a `Pop` dropped the `Pop` when given
  a traversal, and built a wrong key list unless given exactly one or four
  keys.
- `anon/__property` took a single collection argument, so normal calls failed
  with an arity error.
- `util/cast-every-other-param` converted values as well as keys.
- `data/ensure-E` passed its arguments to sqlg in the wrong order, so both
  arities threw.
- `util/inspect-vertex` called a method vertices do not have and always threw.
- Ten functions in `sqlg-clj.util` had no docstring at runtime.
- `db-config` built an invalid JDBC URL for MSSQL and for a keyword `:type`.
- `db-config` threw `NullPointerException`, or built a URL full of `null`s,
  when `:url` was absent and a part was missing. It now names the missing part.
- `anon/__select` threw `ClassCastException` when given a single traversal.

### Added

- `db-config` accepts `:url`, a complete JDBC URL.
- `sqlg-clj.config`: `sqlg-version`, `artifact-version`, `available-dialects`,
  `dialect-dependency`, `version-mismatch`, `check-config!`.
- `graph` and `open-graph` check the configuration first and report a missing
  key, a missing dialect or mismatched sqlg versions. Both take an options
  map; `{:allow-version-mismatch? true}` skips the version comparison.
- The missing-dialect and version-mismatch errors give their advice for
  Leiningen and for deps.edn. The README has a section for deps.edn users.
- `lib-3.1.6` profile. Every `lib-*` profile now also manages `sqlg-core`.
- Tests run on in-memory H2 with no setup, or on PostgreSQL in throwaway
  databases. `test/run_all_version_tests.sh` reports every version.
- `test/upgrade_check.sh`, which shows what happens to a sqlg 3.0.1 database
  opened by the default sqlg.
- `open-graph` accepts any `java.util.Map`, checks properties files that
  configure a SqlgGraph (every file that is not YAML or XML), and rejects
  unsupported arguments instead of returning `nil`.
- `db-config` accepts `postgres` and `sqlserver` as other names for the
  `postgresql` and `mssql` types.

### Changed

- Clojure 1.12.8, potemkin 0.4.9, commons-configuration2 2.15.1,
  java-properties 1.2.3. The explicit Guava dependency is gone.
- `*assert*` is no longer disabled by the build.
- The library compiles with no reflection warnings.
