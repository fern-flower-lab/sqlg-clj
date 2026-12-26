(ns sqlg-clj.util
  (:import (java.util.function Function Consumer Predicate BiPredicate BiFunction BinaryOperator UnaryOperator Supplier)
           (org.apache.tinkerpop.gremlin.process.traversal Traversal)
           (org.apache.tinkerpop.gremlin.structure Element Property)
           (org.umlg.sqlg.structure SqlgGraph)
           (clojure.lang PersistentArrayMap)
           (java.util Map HashMap)))

;; transaction finishers

(defn commit! [^SqlgGraph g]
  (-> g .tx .commit))

(defn rollback! [^SqlgGraph g]
  (-> g .tx .rollback))

(defmacro with-transaction
  "Evaluates body, commits the graph's transaction and returns the body's
  value. If the body or the commit throws, rolls the transaction back and
  rethrows the same throwable; a failure of the rollback itself is attached
  to it as a suppressed exception."
  [g & body]
  `(let [g# ~g]
     (try
       (let [result# (do ~@body)]
         (commit! g#)
         result#)
       (catch Throwable t#
         (try
           (rollback! g#)
           (catch Throwable rollback-failure#
             (.addSuppressed t# rollback-failure#)))
         (throw t#)))))

;; traversal terminators

(defn iterate!
  "Iterates the traversal with the intent of producing side effects."
  [^Traversal t]
  (.iterate t))

(defn next!
  "Returns the next object in the traversal."
  ([^Traversal t]
   (.next t))
  ([^Traversal t i]
   (.next t i)))

(defn into-vec!
  "Returns the objects in the traversal as a vector."
  [^Traversal t]
  (into [] (iterator-seq t)))

(defn into-set!
  "Returns the objects in the traversal as a set."
  [^Traversal t]
  (into #{} (iterator-seq t)))

(defn into-list!
  "Returns the objects in the traversal as a list."
  [^Traversal t]
  (into () (iterator-seq t)))

(defn into-seq!
  "Returns the objects of the traversal as a sequence."
  [^Traversal t]
  (iterator-seq t))

;; utility functions

(defn ^"[Ljava.lang.String;" str-array
  "Converts a collection of strings to a java String array."
  [strs]
  (into-array String strs))

(defn keywords-to-str-array
  "Converts a single keyword or a collection of keywords to a java String array."
  [strs]
  (let [to-convert (if (keyword? strs) [strs] strs)]
    (str-array (map name to-convert))))

(defn cast-param
  "Value is either a T, String, or keyword. If it's a keyword, pass the name."
  [value]
  (if (keyword? value)
    (name value)
    value))

(defn keywordize-param
  "Whatever the value is, try to turn it into the keyword form"
  [value]
  (if (keyword? value)
    value
    (-> value str keyword)))

(defn map-every-nth
  "Applies function f to every nth element in the collection."
  [f coll n]
  (map-indexed #(if (zero? (mod (inc %1) n)) (f %2) %2) coll))

(defn ^"[Ljava.lang.Object;" cast-every-other-param
  "Converts a flat key/value collection to an Object array, applying
   cast-param to the keys only (the items at even positions). Values are
   passed through untouched."
  [coll]
  (to-array (map-indexed (fn [i x] (if (even? i) (cast-param x) x)) coll)))

(defn string-or-keyword
  "Checks if the given value is either a string or keyword."
  [value]
  (clojure.core/or (string? value) (keyword? value)))

(defn map->native ^Map [m & [{:keys [clj? keywordize?]}]]
  (HashMap. ^PersistentArrayMap
            (into {} (for [[k v] m]
                       [(if keywordize? (keywordize-param k) (cast-param k))
                        (if clj? (first v) v)]))))

(defn ^Function f-to-function
  "Converts a function to java.util.function.Function."
  [f]
  (reify Function
    (apply [this arg] (f arg))))

(defn ^UnaryOperator f-to-unaryoperator
  "Converts a function to java.util.function.UnaryOperator."
  [f]
  (reify UnaryOperator
    (apply [this arg] (f arg))))

(defn ^BiFunction f-to-bifunction
  "Converts a function to java.util.function.BiFunction."
  [f]
  (reify BiFunction
    (apply [this arg1 arg2] (f arg1 arg2))))

(defn ^BinaryOperator f-to-binaryoperator
  "Converts a function to java.util.function.BinaryOperator."
  [f]
  (reify BinaryOperator
    (apply [this arg1 arg2] (f arg1 arg2))))

(defn ^"[Ljava.util.function.Function;" fs-to-function-array
  "Converts a collection of functions to a java.util.function.Function array."
  [fs]
  (into-array Function (map f-to-function fs)))

(defn ^Consumer f-to-consumer
  "Converts a function to java.util.function.Consumer."
  [f]
  (reify Consumer
    (accept [this arg] (f arg))))

(defn ^Supplier f-to-supplier
  "Converts a function to java.util.function.Supplier."
  [f]
  (reify Supplier
    (get [this] (f))))

(defn ^Predicate f-to-predicate
  "Converts a function to java.util.function.Predicate."
  [f]
  (reify Predicate
    (test [this arg] (f arg))))

(defn ^BiPredicate f-to-bipredicate
  "Converts a function to java.util.function.BiPredicate."
  [f]
  (reify BiPredicate
    (test [this a b] (f a b))))

(defn inspect-vertex
  "Development helper: Prints the id, label and properties of a vertex (or
   any other graph element) in a readable form.

   Parameters:
     v - The vertex to inspect

   Returns the vertex for chaining."
  [^Element v]
  (println "Vertex:" (.id v) "Label:" (.label v))
  (println "Properties:")
  (doseq [^Property p (sort-by #(.key ^Property %) (iterator-seq (.properties v (make-array String 0))))]
    (println " " (.key p) "=" (.value p)))
  v)
