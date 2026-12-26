(defproject ai.z7/sqlg-clj "0.2.0"
  :description "The SQL Graph with Tinkerpop3 and Clojure"
  :url "https://github.com/fern-flower-lab/sqlg-clj"
  :license {:name "MIT"}

  ;; The default upstream sqlg version. The lib-* profiles in profiles.clj
  ;; replace this list to test the other supported versions.
  ;; Upstream released no MSSQL dialect after 3.0.4.
  :managed-dependencies [[org.umlg/sqlg-core "3.1.6"]
                         [org.umlg/sqlg-c3p0 "3.1.6"]
                         [org.umlg/sqlg-postgres-dialect "3.1.6"]
                         [org.umlg/sqlg-hsqldb-dialect "3.1.6"]
                         [org.umlg/sqlg-h2-dialect "3.1.6"]
                         [org.umlg/sqlg-mariadb-dialect "3.1.6"]
                         [org.umlg/sqlg-mysql-dialect "3.1.6"]
                         [org.umlg/sqlg-mssqlserver-dialect "3.0.4"]]

  ;; No database dialect is bundled: users add the one they need.
  ;; See sqlg-clj.config/dialect-dependency and the README.
  :dependencies [[org.clojure/clojure "1.12.8"]
                 [potemkin "0.4.9"]
                 [org.apache.commons/commons-configuration2 "2.15.1"]
                 [ai.z7/java-properties "1.2.3"]
                 [org.umlg/sqlg-core]
                 [org.umlg/sqlg-c3p0]]

  :source-paths ["src-clj"]
  :global-vars {*warn-on-reflection* true})
