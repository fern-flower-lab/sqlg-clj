;; Later steps of test/upgrade_check.sh: open an existing graph with the sqlg
;; version on the classpath, read it, and write a vertex with a new label.
;; Arguments: <jdbc-url> <user> <password> <new-label>
(require '[sqlg-clj.config :as c] '[sqlg-clj.core :as g] '[sqlg-clj.data :as d] '[sqlg-clj.util :as u])

(let [[url user pass label] *command-line-args*
      step  (fn [what f]
              (try (println "RESULT:" what "->" (f))
                   (catch Throwable t
                     (println "RESULT:" what "-> FAILED:" (.getName (class t)) (.getMessage t)))))]
  (println "RESULT: opening with sqlg" (c/sqlg-version))
  (try
    (let [graph (c/graph (c/db-config {:url url :user user :pass (or pass "")}))]
      (try
        (step "read existing :person names"
              #(-> graph g/traversal g/V (g/has-label :person) (g/values :name) u/into-vec!))
        (step (str "write a vertex with new label " label)
              #(do (d/add-V graph label {:name "new"}) (u/commit! graph) "ok"))
        (finally (.close graph))))
    (catch Throwable t
      (println "RESULT: open -> FAILED:" (.getName (class t)) (.getMessage t)))))
(shutdown-agents)
