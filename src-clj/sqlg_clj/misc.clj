(ns sqlg-clj.misc
  (:require [sqlg-clj.util :as util]
            [sqlg-clj.core :refer [value-map]]))

(defn value-map->clj
  "Converts one result of a value-map step to a Clojure map with keyword
   keys. Each property's value list is reduced to its first value."
  [m]
  (into {} (util/map->native m {:keywordize? true :clj? true})))

(defmacro select->clj
  "Threads the given forms into a traversal, ends it with value-map, and
   returns a lazy sequence of Clojure maps with keyword keys."
  [& t]
  `(map value-map->clj
        (-> ~@t value-map util/into-seq!)))
