(ns sqlg-clj.data-test
  (:require [clojure.test :refer [deftest is testing use-fixtures]]
            [sqlg-clj.core :as g]
            [sqlg-clj.data :as d]
            [sqlg-clj.test-support :as support]
            [sqlg-clj.util :as u])
  (:import (org.apache.tinkerpop.gremlin.structure Edge Vertex)))

(use-fixtures :once support/db-fixture)
(use-fixtures :each support/clean-fixture)

(deftest add-V-label-only
  (let [^Vertex v (d/add-V support/*graph* :t)]
    (is (= "t" (.label v)))))

(deftest add-V-map-form
  (let [^Vertex v (d/add-V support/*graph* :t {:a 1 "b" "x"})]
    (is (= 1 (.value v "a")))
    (is (= "x" (.value v "b")))))

(deftest add-V-key-value-form
  (let [^Vertex v (d/add-V support/*graph* :t :a 1 "b" "x")]
    (is (= "t" (.label v)))
    (is (= 1 (.value v "a")))
    (is (= "x" (.value v "b")))))

(deftest add-V-odd-arguments
  (is (thrown-with-msg? IllegalArgumentException #"key/value"
                        (d/add-V support/*graph* :t :a))))

(deftest add-E-forms-store-values
  (let [g  support/*graph*
        v1 (d/add-V g :p {:n "a"})
        v2 (d/add-V g :p {:n "b"})]
    (testing "no properties"
      (is (= "knows" (.label ^Edge (d/add-E v1 v2 :knows)))))
    (testing "map form"
      (is (= 1 (.value ^Edge (d/add-E v1 v2 :rated {:w 1}) "w"))))
    (testing "key/value form"
      (is (= 1 (.value ^Edge (d/add-E v1 v2 :liked :w 1) "w"))))))

(deftest keyword-values-are-rejected-by-sqlg
  (let [g       support/*graph*
        v1      (d/add-V g :p {:n "a"})
        v2      (d/add-V g :p {:n "b"})
        rejects (fn [label f]
                  (testing label
                    (is (thrown-with-msg? IllegalArgumentException #"Keyword is not supported" (f)))))]
    (rejects "add-V map form"       #(d/add-V g :t {:a :kw}))
    (rejects "add-V key/value form" #(d/add-V g :t :a :kw))
    (rejects "add-E map form"       #(d/add-E v1 v2 :knows {:k :kw}))
    (rejects "add-E key/value form" #(d/add-E v1 v2 :knows :k :kw))
    (rejects "property, one pair"   #(-> g g/traversal g/V (g/property :a :kw) u/iterate!))))

(defn- string-property-type
  "A string property type in the form the sqlg version on the classpath wants:
   PropertyDefinition on 3.x, PropertyType on 2.x."
  []
  (let [string-type (org.umlg.sqlg.structure.PropertyType/STRING)]
    (if-let [definition (try (Class/forName "org.umlg.sqlg.structure.PropertyDefinition")
                             (catch ClassNotFoundException _ nil))]
      (clojure.lang.Reflector/invokeStaticMethod ^Class definition "of" (object-array [string-type]))
      string-type)))

(deftest ensure-E-creates-an-edge-label
  (let [topology (d/topology* support/*graph*)
        from     (d/ensure-V topology :city)
        to       (d/ensure-V topology :country)
        edge     (d/ensure-E from to :located-in)]
    (is (instance? org.umlg.sqlg.structure.topology.EdgeLabel edge))
    (is (= "located-in" (.getLabel ^org.umlg.sqlg.structure.topology.EdgeLabel edge)))))

(deftest ensure-E-with-properties
  (let [topology (d/topology* support/*graph*)
        from     (d/ensure-V topology :author)
        to       (d/ensure-V topology :book)
        ^org.umlg.sqlg.structure.topology.EdgeLabel edge
        (d/ensure-E from to :wrote {:role (string-property-type)})]
    (is (= "wrote" (.getLabel edge)))
    (is (.isPresent (.getProperty edge "role")))))

(deftest inspect-vertex-prints-and-returns-the-vertex
  (let [v       (d/add-V support/*graph* :t {:a 1 :b "x"})
        result  (atom nil)
        printed (with-out-str (reset! result (u/inspect-vertex v)))]
    (is (identical? v @result))
    (is (re-find #"Label: t" printed))
    (is (re-find #"a = 1" printed))
    (is (re-find #"b = x" printed))))
