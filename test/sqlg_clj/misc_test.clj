(ns sqlg-clj.misc-test
  (:require [clojure.test :refer [deftest is use-fixtures]]
            [sqlg-clj.core :as g]
            [sqlg-clj.data :as d]
            [sqlg-clj.misc :as m]
            [sqlg-clj.test-support :as support]
            [sqlg-clj.util :as u]))

(use-fixtures :once support/db-fixture)
(use-fixtures :each support/clean-fixture)

(deftest select->clj-returns-keywordized-maps
  (let [graph support/*graph*]
    (d/add-V graph :person {:name "Alice" :age 30})
    (d/add-V graph :person {:name "Bob" :age 40})
    (u/commit! graph)
    (let [rows (m/select->clj graph g/traversal g/V (g/has-label :person))]
      (is (every? map? rows) "rows are Clojure maps")
      (is (= #{{:name "Alice" :age 30} {:name "Bob" :age 40}} (set rows))))))
