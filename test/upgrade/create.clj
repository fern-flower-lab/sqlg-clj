;; Step 1 of test/upgrade_check.sh: create a small graph with the sqlg version
;; on the classpath. Arguments: <jdbc-url> <user> <password>
(require '[sqlg-clj.config :as c] '[sqlg-clj.data :as d] '[sqlg-clj.util :as u])

(let [[url user pass] *command-line-args*
      graph (c/graph (c/db-config {:url url :user user :pass (or pass "")}))]
  (try
    (d/add-V graph :person {:name "Alice"})
    (u/commit! graph)
    (println "RESULT: created a :person vertex with sqlg" (c/sqlg-version))
    (finally (.close graph))))
(shutdown-agents)
