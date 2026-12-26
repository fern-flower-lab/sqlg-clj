(ns sqlg-clj.core-test
  (:require [clojure.test :refer [deftest is testing use-fixtures]]
            [sqlg-clj.config :as c]
            [sqlg-clj.core :as g]
            [sqlg-clj.data :as d]
            [sqlg-clj.test-support :as support]
            [sqlg-clj.util :as u])
  (:import (org.apache.commons.configuration2 Configuration)
           (org.apache.tinkerpop.gremlin.structure Graph)
           (org.umlg.sqlg.structure SqlgGraph)))

(use-fixtures :once support/db-fixture)
(use-fixtures :each support/clean-fixture)

;; Example-based tests from README.adoc

(deftest test-basic-config
  (testing "Basic configuration loading"
    (let [config (c/db-config {:url "jdbc:h2:mem:x" :user "sa" :pass ""})]
      (is (instance? Configuration config))
      (let [config-map (c/config->clj config)]
        (is (contains? config-map "jdbc.url"))
        (is (contains? config-map "jdbc.username"))
        (is (contains? config-map "jdbc.password"))))))

(deftest test-graph-creation
  (testing "Graph creation"
    (is (instance? SqlgGraph support/*graph*))
    (is (instance? Graph support/*graph*))))

(deftest test-vertex-operations
  (testing "Creating and querying vertices"
    (let [g support/*graph*]
      (d/add-V g :test {:aa 11 :bb 22 :id "v1"})
      (d/add-V g :test {:aa 33 :cc 44 :id "v2"})
      (u/commit! g)
      (let [vxs (-> g g/traversal g/V
                    (g/has-label :test)
                    (g/has :id)
                    (g/order)
                    (g/by :aa)
                    u/into-vec!)]
        (is (= 2 (count vxs))))
      (let [v1-result (-> g g/traversal g/V (g/has-label :test) (g/has :id "v1") u/into-vec!)
            v2-result (-> g g/traversal g/V (g/has-label :test) (g/has :id "v2") u/into-vec!)]
        (is (= 1 (count v1-result)))
        (is (= 1 (count v2-result)))
        (is (= 11 (g/value (first v1-result) :aa)))
        (is (= 22 (g/value (first v1-result) :bb)))
        (is (= 33 (g/value (first v2-result) :aa)))
        (is (= 44 (g/value (first v2-result) :cc)))))))

(deftest test-edge-operations
  (testing "Creating and querying edges"
    (let [g  support/*graph*
          v1 (d/add-V g :person {:name "Alice" :id "alice1"})
          v2 (d/add-V g :person {:name "Bob" :id "bob1"})]
      (d/add-E v1 v2 :knows {:since 2020 :id "edge1"})
      (u/commit! g)
      (let [alice (-> g g/traversal g/V (g/has-label :person) (g/has :id "alice1") u/into-vec!)]
        (is (= 1 (count alice))))
      (let [knows-edges (-> g g/traversal g/V
                            (g/has-label :person)
                            (g/has :id "alice1")
                            (g/outE :knows)
                            u/into-vec!)]
        (is (= 1 (count knows-edges)))
        (is (= 2020 (g/value (first knows-edges) :since))))
      (let [bob (-> g g/traversal g/V (g/has-label :person) (g/has :id "bob1") u/into-vec!)]
        (is (= 1 (count bob)))
        (is (= "Bob" (g/value (first bob) :name)))))))

(deftest test-transactions
  (testing "Transaction commit/rollback"
    (let [g support/*graph*]
      (d/add-V g :test-commit {:prop "test" :id "commit-v1"})
      (u/commit! g)
      (let [vertices (-> g g/traversal g/V (g/has-label :test-commit) (g/has :id "commit-v1") u/into-vec!)]
        (is (= 1 (count vertices))))
      (d/add-V g :test-rollback {:prop "test" :id "rollback-v1"})
      (u/rollback! g)
      (let [vertices (-> g g/traversal g/V (g/has-label :test-rollback) (g/has :id "rollback-v1") u/into-vec!)]
        (is (= 0 (count vertices)))))))
