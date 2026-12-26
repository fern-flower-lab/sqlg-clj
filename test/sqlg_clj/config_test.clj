(ns sqlg-clj.config-test
  (:require [clojure.test :refer [deftest is testing]]
            [sqlg-clj.config :as c]))

(defn- url [m] (get (c/config->clj (c/db-config m)) "jdbc.url"))

(deftest db-config-url-forms
  (testing "host/port/name parts"
    (is (= "jdbc:postgresql://localhost:5432/sample"
           (url {:type "postgresql" :host "localhost" :port 5432 :name "sample" :user "u" :pass "p"})))
    (is (= "jdbc:postgresql://localhost:5432/sample"
           (url {:type :postgresql :host "localhost" :port 5432 :name "sample" :user "u" :pass "p"}))))
  (testing "a complete :url wins over the parts"
    (is (= "jdbc:h2:mem:x;DB_CLOSE_DELAY=-1"
           (url {:url "jdbc:h2:mem:x;DB_CLOSE_DELAY=-1" :type "postgresql" :host "ignored" :user "sa" :pass ""}))))
  (testing "MSSQL uses the sqlserver URL shape"
    (doseq [t ["mssql" "sqlserver" :mssql]]
      (is (= "jdbc:sqlserver://db:1433;databaseName=sample"
             (url {:type t :host "db" :port 1433 :name "sample" :user "u" :pass "p"}))))))

(deftest db-config-credentials
  (let [m (c/config->clj (c/db-config {:url "jdbc:h2:mem:x" :user "sa" :pass ""}))]
    (is (= "sa" (get m "jdbc.username")))
    (is (= "" (get m "jdbc.password")) "empty-string password is kept"))
  (is (not (contains? (c/config->clj (c/db-config {:url "jdbc:h2:mem:x" :user "sa"})) "jdbc.password"))
      "a missing password is left out; the pre-flight check reports it later"))

;; Facts these tests rely on, checked on sqlg 2.1.6 and 3.1.6 (2026-12-26):
;; - org.umlg.sqlg.SqlgPlugin/load throws IllegalStateException "Could not find
;;   suitable Sqlg plugin for the JDBC URL" when no dialect matches.
;; - org.umlg.sqlg.structure.ds.JNDIDataSource/isJNDIUrl recognises "jndi:" URLs.
;; - sqlg-core, sqlg-c3p0 and every dialect jar carry
;;   META-INF/maven/org.umlg/<artifact>/pom.properties.
;; The test classpath holds the H2 and PostgreSQL dialects only.

(defn- error-data
  "Runs f and returns the ex-data of the ExceptionInfo it throws, with the
   message under :message. Returns nil if nothing is thrown."
  [f]
  (try (f) nil
       (catch clojure.lang.ExceptionInfo e
         (assoc (ex-data e) :message (ex-message e)))))

(deftest sqlg-version-is-readable
  (is (re-matches #"\d+\.\d+\.\d+" (c/sqlg-version)))
  (is (= (c/sqlg-version) (c/artifact-version "sqlg-core")))
  (is (nil? (c/artifact-version "no-such-artifact"))))

(deftest available-dialects-on-test-classpath
  (is (= #{:h2 :postgresql} (c/available-dialects))))

(deftest dialect-dependency-shapes
  (let [d (c/dialect-dependency "postgresql")
        v (c/sqlg-version)]
    (is (= :postgresql (:type d)))
    (is (= "org.umlg/sqlg-postgres-dialect" (:artifact d)))
    (is (= v (:version d)))
    (is (= (format "[org.umlg/sqlg-postgres-dialect \"%s\"]" v) (:lein d)))
    (is (= (format "org.umlg/sqlg-postgres-dialect {:mvn/version \"%s\"}" v) (:deps-edn d)))
    (is (nil? (:note d))))
  (is (= :postgresql (:type (c/dialect-dependency :postgres))))
  (is (= :mssql (:type (c/dialect-dependency "sqlserver"))))
  (is (= "org.umlg/sqlg-mssqlserver-dialect" (:artifact (c/dialect-dependency :mssql))))
  (is (thrown? clojure.lang.ExceptionInfo (c/dialect-dependency :oracle))))

(deftest mssql-dependency-follows-the-last-release
  (with-redefs [c/sqlg-version (constantly "3.1.6")]
    (let [d (c/dialect-dependency :mssql)]
      (is (= "3.0.4" (:version d)))
      (is (re-find #"untested" (:note d)))))
  (with-redefs [c/sqlg-version (constantly "3.0.1")]
    (let [d (c/dialect-dependency :mssql)]
      (is (= "3.0.1" (:version d)))
      (is (nil? (:note d))))))

(deftest version-mismatch-is-pure
  (is (nil? (c/version-mismatch {"sqlg-core" "3.1.6" "sqlg-c3p0" "3.1.6" "sqlg-h2-dialect" nil})))
  (is (nil? (c/version-mismatch {"sqlg-core" nil})))
  (is (nil? (c/version-mismatch {})))
  (is (= {"sqlg-core" "3.1.6" "sqlg-c3p0" "3.0.4"}
         (c/version-mismatch {"sqlg-core" "3.1.6" "sqlg-c3p0" "3.0.4" "sqlg-h2-dialect" nil}))))

(deftest check-config-accepts-valid-h2
  (let [conf (c/db-config {:url "jdbc:h2:mem:ok" :user "sa" :pass ""})]
    (is (identical? conf (c/check-config! conf)))))

(deftest check-config-reports-missing-keys
  (let [d (error-data #(c/check-config! (c/db-config {:url "jdbc:h2:mem:x" :user "sa"})))]
    (is (= :sqlg-clj.config/missing-config (:type d)))
    (is (= "jdbc.password" (:key d)))
    (is (re-find #"jdbc\.password" (:message d))))
  (let [d (error-data #(c/check-config! (c/db-config {:url "jdbc:h2:mem:x" :pass ""})))]
    (is (= :sqlg-clj.config/missing-config (:type d)))
    (is (= "jdbc.username" (:key d))))
  (let [d (error-data #(c/check-config! (org.apache.commons.configuration2.BaseConfiguration.)))]
    (is (= :sqlg-clj.config/missing-config (:type d)))
    (is (= "jdbc.url" (:key d)))))

(deftest check-config-reports-missing-dialect
  (testing "a database sqlg has a dialect for"
    (let [d (error-data #(c/check-config! (c/db-config {:url "jdbc:mysql://localhost/x" :user "u" :pass "p"})))]
      (is (= :sqlg-clj.config/missing-dialect (:type d)))
      (is (= "jdbc:mysql://localhost/x" (:url d)))
      (is (= "org.umlg/sqlg-mysql-dialect" (:artifact (:dependency d))))
      (is (re-find #"New project: add \[org\.umlg/sqlg-mysql-dialect" (:message d)))
      (is (re-find #"Migrating from 0\.1\.0" (:message d)))
      (testing "the dependency is shown for Leiningen and for deps.edn"
        (is (re-find #"\[org\.umlg/sqlg-mysql-dialect \"[\d.]+\"\] \(Leiningen\)" (:message d)))
        (is (re-find #"org\.umlg/sqlg-mysql-dialect \{:mvn/version \"[\d.]+\"\} \(deps\.edn\)" (:message d))))))
  (testing "a database sqlg has no dialect for"
    (let [d (error-data #(c/check-config! (c/db-config {:url "jdbc:oracle:thin:@h:1521:x" :user "u" :pass "p"})))]
      (is (= :sqlg-clj.config/missing-dialect (:type d)))
      (is (nil? (:dependency d)))
      (is (re-find #"knows no dialect" (:message d))))))

(deftest check-config-reports-version-mismatch
  (let [conf  (c/db-config {:url "jdbc:h2:mem:x" :user "sa" :pass ""})
        mixed {"sqlg-core" "3.1.6" "sqlg-c3p0" "3.0.4"}]
    (with-redefs [c/version-mismatch (constantly mixed)]
      (let [d (error-data #(c/check-config! conf))]
        (is (= :sqlg-clj.config/version-mismatch (:type d)))
        (is (= mixed (:versions d)))
        (is (re-find #"sqlg-c3p0 3\.0\.4" (:message d)))
        (is (re-find #":allow-version-mismatch\?" (:message d)))
        (testing "the pinning advice covers Leiningen and deps.edn"
          (is (re-find #":managed-dependencies" (:message d)))
          (is (re-find #"deps\.edn" (:message d)))))
      (is (identical? conf (c/check-config! conf {:allow-version-mismatch? true}))))))

(deftest check-config-passes-what-is-really-on-the-classpath
  (let [seen (atom nil)
        real c/version-mismatch]
    (with-redefs [c/version-mismatch (fn [versions] (reset! seen versions) (real versions))]
      (c/check-config! (c/db-config {:url "jdbc:h2:mem:x" :user "sa" :pass ""})))
    (is (= #{"sqlg-core" "sqlg-c3p0" "sqlg-h2-dialect"} (set (keys @seen))))
    (is (= #{(c/sqlg-version)} (set (vals @seen))))))

(deftest check-config-is-best-effort-about-versions
  (let [conf (c/db-config {:url "jdbc:h2:mem:x" :user "sa" :pass ""})]
    (with-redefs [c/artifact-version (constantly nil)]
      (is (nil? (c/sqlg-version)))
      (is (identical? conf (c/check-config! conf))))))

(deftest check-config-leaves-jndi-alone
  (let [conf (c/db-config {:url "jndi:java:comp/env/jdbc/graph"})]
    (is (identical? conf (c/check-config! conf)))))

(deftest graph-runs-the-check
  (let [d (error-data #(c/graph (c/db-config {:url "jdbc:h2:mem:x" :user "sa"})))]
    (is (= :sqlg-clj.config/missing-config (:type d))))
  (let [d (error-data #(c/open-graph (c/db-config {:url "jdbc:mysql://localhost/x" :user "u" :pass "p"})))]
    (is (= :sqlg-clj.config/missing-dialect (:type d))))
  (let [d (error-data #(c/open-graph {"gremlin.graph" "org.umlg.sqlg.structure.SqlgGraph"
                                      "jdbc.url"      "jdbc:h2:mem:x"
                                      "jdbc.username" "sa"}))]
    (is (= :sqlg-clj.config/missing-config (:type d)))))

(deftest open-graph-skips-check-for-non-sqlg-maps
  (with-redefs [c/check-config! (fn [& _] (throw (ex-info "must not run" {})))]
    (let [thrown (try (c/open-graph {"gremlin.graph" "com.example.NotSqlg"}) nil
                      (catch Throwable t t))]
      (is (some? thrown) "GraphFactory rejects the unknown graph class")
      (is (not= "must not run" (ex-message thrown))))))

(deftest db-config-reports-missing-parts
  (testing "no :url and no parts"
    (let [d (error-data #(c/db-config {:user "u" :pass "p"}))]
      (is (= :sqlg-clj.config/missing-config (:type d)))
      (is (= :type (:key d)))
      (is (re-find #":url" (:message d)))))
  (testing "some parts"
    (doseq [[part params] {:host {:type "postgresql" :port 5432 :name "n"}
                           :port {:type "postgresql" :host "h" :name "n"}
                           :name {:type "postgresql" :host "h" :port 5432}}]
      (let [d (error-data #(c/db-config (assoc params :user "u" :pass "p")))]
        (is (= :sqlg-clj.config/missing-config (:type d)) (str part))
        (is (= part (:key d))))))
  (testing "blank parts count as missing"
    (is (= :host (:key (error-data #(c/db-config {:type "postgresql" :host "" :port 5432 :name "n" :user "u" :pass "p"})))))))

(deftest dialect-dependency-rejects-nil
  (let [d (error-data #(c/dialect-dependency nil))]
    (is (some? d) "an ex-info, not a NullPointerException")
    (is (re-find #"Known types" (:message d)))))

(deftest check-config-rejects-blank-username
  (let [d (error-data #(c/check-config! (c/db-config {:url "jdbc:h2:mem:x" :user "  " :pass ""})))]
    (is (= :sqlg-clj.config/missing-config (:type d)))
    (is (= "jdbc.username" (:key d)))))

(deftest open-graph-handles-java-maps
  (let [conf (doto (java.util.HashMap.)
               (.put "gremlin.graph" "org.umlg.sqlg.structure.SqlgGraph")
               (.put "jdbc.url" "jdbc:h2:mem:x")
               (.put "jdbc.username" "sa"))
        d    (error-data #(c/open-graph conf))]
    (is (= :sqlg-clj.config/missing-config (:type d)) "a java.util.Map is checked like a Clojure map")
    (is (= "jdbc.password" (:key d)))))

(deftest open-graph-rejects-unsupported-arguments
  (doseq [bad [42 nil :keyword]]
    (let [d (error-data #(c/open-graph bad))]
      (is (= :sqlg-clj.config/unsupported-config (:type d)) (pr-str bad)))))

(defn- properties-file
  (^java.io.File [content] (properties-file content ".properties"))
  (^java.io.File [content extension]
   (doto (java.io.File/createTempFile "sqlg-clj-test" extension)
     (.deleteOnExit)
     (spit content))))

(deftest open-graph-checks-properties-files
  (testing "a SqlgGraph file with no password is rejected before sqlg sees it"
    (let [file (properties-file (str "gremlin.graph=org.umlg.sqlg.structure.SqlgGraph\n"
                                     "jdbc.url=jdbc:h2:mem:fromfile1\n"
                                     "jdbc.username=sa\n"))
          d    (error-data #(c/open-graph (.getPath file)))]
      (is (= :sqlg-clj.config/missing-config (:type d)))
      (is (= "jdbc.password" (:key d)))))
  (testing "a complete SqlgGraph file opens"
    (let [file  (properties-file (str "gremlin.graph=org.umlg.sqlg.structure.SqlgGraph\n"
                                      "jdbc.url=jdbc:h2:mem:fromfile2\n"
                                      "jdbc.username=sa\n"
                                      "jdbc.password=\n"))
          graph (c/open-graph (.getPath file))]
      (try
        (is (instance? org.umlg.sqlg.structure.SqlgGraph graph))
        (finally (.close ^org.umlg.sqlg.structure.SqlgGraph graph))))))

(deftest open-graph-checks-files-with-any-properties-style-extension
  ;; GraphFactory reads every file that is not YAML or XML as properties.
  (doseq [extension [".conf" ".cfg" ".PROPERTIES" ""]]
    (let [file (properties-file (str "gremlin.graph=org.umlg.sqlg.structure.SqlgGraph\n"
                                     "jdbc.url=jdbc:h2:mem:anyext\n"
                                     "jdbc.username=sa\n")
                                extension)
          d    (error-data #(c/open-graph (.getPath file)))]
      (is (= :sqlg-clj.config/missing-config (:type d)) (pr-str extension))
      (is (= "jdbc.password" (:key d))))))

(deftest db-config-accepts-type-aliases
  (doseq [t ["postgres" :postgres "postgresql" :postgresql]]
    (is (= "jdbc:postgresql://h:5432/n"
           (url {:type t :host "h" :port 5432 :name "n" :user "u" :pass "p"}))
        (pr-str t))))
