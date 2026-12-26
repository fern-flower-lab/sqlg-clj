(ns sqlg-clj.steps-test
  "Step-level tests: they build traversals and inspect the steps, with no database."
  (:require [clojure.test :refer [deftest is testing]]
            [sqlg-clj.anon :as a]
            [sqlg-clj.core :as g])
  (:import (org.apache.tinkerpop.gremlin.process.traversal Pop Traversal)
           (org.apache.tinkerpop.gremlin.process.traversal.dsl.graph GraphTraversal)
           (org.apache.tinkerpop.gremlin.process.traversal.step.map PropertiesStep)))

(defn- t [] (a/__out :knows))

(defn- last-step [^Traversal traversal]
  (last (.getSteps (.asAdmin traversal))))

(deftest anon-macro-compiles
  (is (instance? GraphTraversal (eval '(sqlg-clj.core/__ (out :knows)))))
  (is (re-find #"VertexStep\(OUT,\[knows\]"
               (str (eval '(sqlg-clj.core/__ (out :knows) (sqlg-clj.core/has :name)))))))

(deftest properties-any-number-of-keys
  (doseq [ks [[] [:a] [:a :b] [:a :b :c]]]
    (testing (str (count ks) " keys")
      (let [step (last-step (apply g/properties (t) ks))]
        (is (instance? PropertiesStep step))
        (is (= (mapv name ks) (vec (.getPropertyKeys ^PropertiesStep step))))))))

(defn- select-keys-pattern
  "One key renders as SelectOneStep(last,a,...), several as SelectStep(last,[a, b])."
  [ks]
  (if (= 1 (count ks))
    (re-pattern (str "\\(last," (name (first ks)) "[,)]"))
    (re-pattern (str "\\(last,\\[" (clojure.string/join ", " (map name ks)) "\\]\\)"))))

(deftest select-with-pop-keeps-keys-in-order
  (doseq [n (range 1 6)]
    (let [ks (take n [:a :b :c :d :e])]
      (testing (str n " keys")
        (is (re-find (select-keys-pattern ks)
                     (str (last-step (apply g/select (t) Pop/last ks)))))))))

(deftest select-with-pop-and-traversal-keeps-pop
  (let [s (str (last-step (g/select (t) Pop/last (a/__out :x))))]
    (is (re-find #"last" s))
    (is (not (re-find #"\(null" s)))))

(deftest anon-select-matches-core
  (doseq [n (range 1 6)]
    (let [ks (take n [:a :b :c :d :e])]
      (testing (str n " keys")
        (is (re-find (select-keys-pattern ks)
                     (str (last-step (apply a/__select Pop/last ks)))))))))

(deftest anon-property-takes-arguments
  (is (re-find #"AddPropertyStep" (str (last-step (a/__property :a 1)))))
  (is (re-find #"AddPropertyStep" (str (last-step (eval '(sqlg-clj.core/__ (property :a 1))))))))

(deftest property-extra-pairs-keep-keyword-values
  (testing "core"
    (let [s (str (last-step (g/property (t) :a 1 :b :kw)))]
      (is (re-find #"b=\[:kw\]" s) s)))
  (testing "anon"
    (let [s (str (last-step (a/__property :a 1 :b :kw)))]
      (is (re-find #"b=\[:kw\]" s) s))))

(deftest option-adds-branches
  (testing "with a pick token, on a choose step"
    (let [s (str (last-step (-> (t)
                                (g/choose (a/__label))
                                (g/option "person" (a/__out :created)))))]
      (is (re-find #"person" s) s)
      (is (re-find #"created" s) s)))
  (testing "without a pick token, on a branch step"
    (let [s (str (last-step (-> (t)
                                (g/branch (a/__label))
                                (g/option "person" (a/__out :created))
                                (g/option (a/__out :anything)))))]
      (is (re-find #"created" s) s)
      (is (re-find #"anything" s) s))))

(deftest anon-select-accepts-a-traversal
  (is (re-find #"TraversalSelectStep" (str (last-step (a/__select (a/__out :x)))))))
