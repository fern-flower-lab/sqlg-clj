(ns sqlg-clj.test-support
  "Fixtures that give each test namespace a fresh database.

   With no environment set the database is in-memory H2. When SQLG_TEST_HOST
   is set it is a throwaway PostgreSQL database that the fixture creates and
   drops; no other database on that server is read or written.

   Environment for PostgreSQL:
     SQLG_TEST_HOST     - selects PostgreSQL
     SQLG_TEST_PORT     - default 5432
     SQLG_TEST_USER     - required; needs permission to create databases
     SQLG_TEST_PASS     - default empty
     SQLG_TEST_DB       - name prefix of the throwaway database, default sqlgtest
     SQLG_TEST_ADMIN_DB - existing database to issue CREATE/DROP DATABASE from,
                          default postgres"
  (:require [clojure.string :as str]
            [sqlg-clj.config :as c]
            [sqlg-clj.core :as g]
            [sqlg-clj.util :as u])
  (:import (java.sql DriverManager)
           (java.util UUID)
           (org.umlg.sqlg.structure SqlgGraph)))

(def ^:dynamic *graph*
  "The open SqlgGraph of the current test namespace."
  nil)

(defn- env [k]
  (let [v (System/getenv k)]
    (when-not (str/blank? v) v)))

(defn target
  "The database the tests run against: :postgres or :h2."
  []
  (if (env "SQLG_TEST_HOST") :postgres :h2))

(defn- fresh-name []
  (let [prefix (or (env "SQLG_TEST_DB") "sqlgtest")]
    (when-not (re-matches #"[a-z][a-z0-9_]*" prefix)
      (throw (ex-info (str "SQLG_TEST_DB must be lower-case letters, digits and underscores, got: " prefix)
                      {:prefix prefix})))
    (str prefix "_" (subs (str/replace (str (UUID/randomUUID)) "-" "") 0 12))))

(defn- pg-settings []
  (let [user (env "SQLG_TEST_USER")]
    (when-not user
      (throw (ex-info "SQLG_TEST_HOST is set, so SQLG_TEST_USER must be set too." {})))
    {:host  (env "SQLG_TEST_HOST")
     :port  (or (env "SQLG_TEST_PORT") "5432")
     :user  user
     :pass  (or (System/getenv "SQLG_TEST_PASS") "")
     :admin (or (env "SQLG_TEST_ADMIN_DB") "postgres")}))

(defn- pg-admin!
  "Runs one statement on the maintenance database. Only CREATE DATABASE and
   DROP DATABASE for the throwaway database go through here."
  [{:keys [host port user pass admin]} sql]
  (with-open [conn (DriverManager/getConnection
                     (format "jdbc:postgresql://%s:%s/%s" host port admin) user pass)
              stmt (.createStatement conn)]
    (.executeUpdate stmt sql)))

(defn- create-db!
  "Creates a fresh database. Returns {:config <db-config map> :drop! <fn>}."
  []
  (let [db (fresh-name)]
    (case (target)
      :h2
      {:config {:url (str "jdbc:h2:mem:" db ";DB_CLOSE_DELAY=-1") :user "sa" :pass ""}
       :drop!  (fn [])}

      :postgres
      (let [{:keys [host port user pass] :as pg} (pg-settings)]
        (try
          (pg-admin! pg (str "CREATE DATABASE " db))
          (catch Exception e
            (throw (ex-info (format (str "Could not create throwaway database %s on %s:%s as role %s. "
                                         "The role needs permission to create databases. Cause: %s")
                                    db host port user (.getMessage e))
                            {:database db :role user} e))))
        (println (format "sqlg-clj tests: created throwaway database %s on %s:%s" db host port))
        {:config {:type "postgresql" :host host :port port :name db :user user :pass pass}
         :drop!  (fn [] (pg-admin! pg (str "DROP DATABASE " db)))}))))

(defn db-fixture
  "A :once fixture. Creates a fresh database, opens the graph, binds *graph*,
   and afterwards closes the graph and removes the database, pass or fail.

   A failure to clean up never hides a failure of the tests: it is attached
   to that failure as a suppressed exception. With no test failure, the
   clean-up failure is thrown, so a leftover database does not go unnoticed."
  [f]
  (let [{:keys [config drop!]} (create-db!)
        failure  (volatile! nil)
        cleanup! (fn [step]
                   (try (step)
                        (catch Throwable t
                          (if-let [^Throwable earlier @failure]
                            (.addSuppressed earlier t)
                            (vreset! failure t)))))]
    (try
      (let [^SqlgGraph graph (c/graph (c/db-config config))]
        (try
          (binding [*graph* graph] (f))
          (catch Throwable t (vreset! failure t))
          (finally (cleanup! #(.close graph)))))
      (catch Throwable t (vreset! failure t)))
    (cleanup! drop!)
    (when-let [t @failure]
      (throw t))))

(defn- drop-all! [g]
  (-> g g/traversal g/E g/drop u/iterate!)
  (-> g g/traversal g/V g/drop u/iterate!)
  (u/commit! g))

(defn clean-fixture
  "An :each fixture. Removes every edge and vertex before and after a test.

   Cleaning commits whatever the test left open. It rolls back only when that
   fails (a transaction the database has aborted), because H2 cannot roll back
   schema changes: rolling back a transaction that created a label leaves
   sqlg's view of the schema out of step with the database."
  [f]
  (drop-all! *graph*)
  (try (f)
       (finally
         (try
           (drop-all! *graph*)
           (catch Exception _
             (u/rollback! *graph*)
             (drop-all! *graph*))))))
