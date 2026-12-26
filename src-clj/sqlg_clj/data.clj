(ns sqlg-clj.data
  (:require [sqlg-clj.util :as util])
  (:import (org.umlg.sqlg.structure SqlgGraph)
           (org.apache.tinkerpop.gremlin.process.traversal.dsl.graph GraphTraversalSource)
           (org.umlg.sqlg.structure.topology Topology VertexLabel IndexType EdgeLabel)
           (org.apache.tinkerpop.gremlin.structure Edge T Vertex)
           (java.util Map)))

(defn topology ^GraphTraversalSource [^SqlgGraph g]
  (.topology g))

(defn topology* ^Topology [^SqlgGraph g]
  (.getTopology g))

(defn ensure-V ^VertexLabel
  ([^Topology t label]
   (.ensureVertexLabelExist t
                            ^String (util/cast-param label)))
  ([^Topology t label m]
   (.ensureVertexLabelExist t
                            ^String (util/cast-param label)
                            (util/map->native m))))

(def ensureV ensure-V)

(defn V-property [^VertexLabel vl prop]
  (some-> vl (.getProperty (util/cast-param prop)) (.orElse nil)))

(def Vproperty V-property)

(defn ensure-Idx [^VertexLabel vl ^IndexType itype & props]
  (some-> vl (.ensureIndexExists itype props)))

(def ensureIdx ensure-Idx)

(defn ensure-E
  "Ensures an edge label exists from one vertex label to another and returns
   it. m is an optional map of property name to sqlg property type
   (PropertyDefinition on sqlg 3.x, PropertyType on 2.x)."
  (^EdgeLabel [^VertexLabel vl-from ^VertexLabel vl-to label]
   (.ensureEdgeLabelExist vl-from ^String (util/cast-param label) vl-to))
  (^EdgeLabel [^VertexLabel vl-from ^VertexLabel vl-to label m]
   (.ensureEdgeLabelExist vl-from ^String (util/cast-param label) vl-to ^Map (util/map->native m))))

(def ensureE ensure-E)

(defn- key-values
  "Normalises property arguments, either one map or flat key/value pairs, to
   a flat sequence of pairs. Throws on an odd number of flat arguments."
  [params]
  (cond
    (and (= (count params) 1) (map? (first params)))
    (mapcat identity (first params))

    (odd? (count params))
    (throw (IllegalArgumentException.
             (str "Properties must be a single map or key/value pairs; got an odd number of key/value arguments: "
                  (count params))))

    :else params))

(defn add-V
  "Adds a vertex with the given label straight to the graph.

   Properties are optional: either one map, (add-V g :person {:name \"Alice\"}),
   or key/value pairs, (add-V g :person :name \"Alice\"). Keys may be keywords
   or strings. Values are passed to sqlg untouched."
  ^Vertex [^SqlgGraph g label & params]
  (.addVertex g ^"[Ljava.lang.Object;"
              (to-array (concat [T/label (util/cast-param label)]
                                (util/cast-every-other-param (key-values params))))))

(def addV add-V)

(defn add-E
  "Adds an edge with the given label from v-from to v-to.

   Properties are optional: either one map or key/value pairs, as for add-V.
   Values are passed to sqlg untouched."
  ^Edge [^Vertex v-from ^Vertex v-to label & params]
  (.addEdge v-from ^String (util/cast-param label) v-to
            (util/cast-every-other-param (key-values params))))

(def addE add-E)
