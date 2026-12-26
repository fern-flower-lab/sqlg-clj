{;; Development and test classpath. The H2 and PostgreSQL dialects are needed to
 ;; run the tests; their versions come from the active :managed-dependencies.
 :dev          {:global-vars  {*assert* true}
                :dependencies [[org.umlg/sqlg-h2-dialect]
                               [org.umlg/sqlg-postgres-dialect]]}

 :logging      {:dependencies [[ch.qos.logback/logback-classic "1.6.10"
                                :exclusions [org.slf4j/slf4j-api]]
                               [org.slf4j/jul-to-slf4j "2.0.20"]
                               [org.slf4j/jcl-over-slf4j "2.0.20"]
                               [org.slf4j/log4j-over-slf4j "2.0.20"]
                               [org.clojure/tools.logging "1.3.2"]]}

 :lib-3.1.6    {:managed-dependencies ^:replace
                                      [[org.umlg/sqlg-core "3.1.6"]
                                       [org.umlg/sqlg-c3p0 "3.1.6"]
                                       [org.umlg/sqlg-postgres-dialect "3.1.6"]
                                       [org.umlg/sqlg-hsqldb-dialect "3.1.6"]
                                       [org.umlg/sqlg-h2-dialect "3.1.6"]
                                       [org.umlg/sqlg-mariadb-dialect "3.1.6"]
                                       [org.umlg/sqlg-mysql-dialect "3.1.6"]
                                       [org.umlg/sqlg-mssqlserver-dialect "3.0.4"]]}

 :lib-3.1.1    {:managed-dependencies ^:replace
                                      [[org.umlg/sqlg-core "3.1.1"]
                                       [org.umlg/sqlg-c3p0 "3.1.1"]
                                       [org.umlg/sqlg-postgres-dialect "3.1.1"]
                                       [org.umlg/sqlg-hsqldb-dialect "3.1.1"]
                                       [org.umlg/sqlg-h2-dialect "3.1.1"]
                                       [org.umlg/sqlg-mariadb-dialect "3.1.1"]
                                       [org.umlg/sqlg-mysql-dialect "3.1.1"]
                                       [org.umlg/sqlg-mssqlserver-dialect "3.0.4"]]}

 :lib-3.0.4    {:managed-dependencies ^:replace
                                      [[org.umlg/sqlg-core "3.0.4"]
                                       [org.umlg/sqlg-c3p0 "3.0.4"]
                                       [org.umlg/sqlg-postgres-dialect "3.0.4"]
                                       [org.umlg/sqlg-hsqldb-dialect "3.0.4"]
                                       [org.umlg/sqlg-h2-dialect "3.0.4"]
                                       [org.umlg/sqlg-mariadb-dialect "3.0.4"]
                                       [org.umlg/sqlg-mysql-dialect "3.0.4"]
                                       [org.umlg/sqlg-mssqlserver-dialect "3.0.4"]]}

 :lib-3.0.1    {:managed-dependencies ^:replace
                                      [[org.umlg/sqlg-core "3.0.1"]
                                       [org.umlg/sqlg-c3p0 "3.0.1"]
                                       [org.umlg/sqlg-postgres-dialect "3.0.1"]
                                       [org.umlg/sqlg-hsqldb-dialect "3.0.1"]
                                       [org.umlg/sqlg-h2-dialect "3.0.1"]
                                       [org.umlg/sqlg-mariadb-dialect "3.0.1"]
                                       [org.umlg/sqlg-mysql-dialect "3.0.1"]
                                       [org.umlg/sqlg-mssqlserver-dialect "3.0.1"]]}

 :lib-2.1.6    {:managed-dependencies ^:replace
                                      [[org.umlg/sqlg-core "2.1.6"]
                                       [org.umlg/sqlg-c3p0 "2.1.6"]
                                       [org.umlg/sqlg-postgres-dialect "2.1.6"]
                                       [org.umlg/sqlg-hsqldb-dialect "2.1.6"]
                                       [org.umlg/sqlg-h2-dialect "2.1.6"]
                                       [org.umlg/sqlg-mariadb-dialect "2.1.6"]
                                       [org.umlg/sqlg-mysql-dialect "2.1.6"]
                                       [org.umlg/sqlg-mssqlserver-dialect "2.1.6"]
                                       ;; sqlg 2.1.6 asks for Guava as an open
                                       ;; range; pin it so builds are repeatable.
                                       [com.google.guava/guava "31.1-jre"]]}

 :uberjar      {:aot :all}}
