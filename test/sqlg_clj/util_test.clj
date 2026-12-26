(ns sqlg-clj.util-test
  (:require [clojure.test :refer [deftest is]]
            [sqlg-clj.util :as u]))

(defn- recording
  "Runs f with commit! and rollback! replaced by recorders. Returns [result calls]."
  [f]
  (let [calls (atom [])]
    (with-redefs [u/commit!   (fn [_] (swap! calls conj :commit) nil)
                  u/rollback! (fn [_] (swap! calls conj :rollback) nil)]
      [(f) @calls])))

(deftest with-transaction-returns-body-value
  (let [[result calls] (recording #(u/with-transaction :g 41 42))]
    (is (= 42 result))
    (is (= [:commit] calls))))

(deftest with-transaction-rethrows
  (let [boom (ex-info "boom" {})
        [caught calls] (recording #(try (u/with-transaction :g (throw boom))
                                        (catch Throwable t t)))]
    (is (identical? boom caught))
    (is (= [:rollback] calls))))

(deftest with-transaction-evaluates-graph-once
  (let [n (atom 0)]
    (recording #(u/with-transaction (do (swap! n inc) :g) :body))
    (is (= 1 @n))))

(deftest with-transaction-rollback-failure
  (let [boom (ex-info "boom" {})
        caught (with-redefs [u/commit!   (fn [_] nil)
                             u/rollback! (fn [_] (throw (ex-info "rb" {})))]
                 (try (u/with-transaction :g (throw boom))
                      (catch Throwable t t)))]
    (is (identical? boom caught) "the body's error wins over the rollback's")
    (is (= ["rb"] (map #(.getMessage ^Throwable %) (.getSuppressed ^Throwable caught))))))

(deftest util-docstrings
  (doseq [s '[str-array keywords-to-str-array f-to-function f-to-unaryoperator f-to-bifunction
              f-to-binaryoperator f-to-consumer f-to-supplier f-to-predicate f-to-bipredicate]]
    (is (string? (:doc (meta (ns-resolve 'sqlg-clj.util s)))) (str s))))

(deftest cast-every-other-param-casts-keys-only
  (is (= ["k" :v "k2" :v2] (vec (u/cast-every-other-param [:k :v :k2 :v2]))))
  (is (= ["k" 1] (vec (u/cast-every-other-param ["k" 1]))))
  (is (= [] (vec (u/cast-every-other-param [])))))
