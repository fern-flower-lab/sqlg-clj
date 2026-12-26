(ns sqlg-clj.config
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [java-properties.core :as jconf])
  (:import (org.apache.commons.configuration2 BaseConfiguration Configuration ConfigurationConverter MapConfiguration)
           (org.apache.commons.configuration2.builder.fluent Configurations)
           (org.apache.tinkerpop.gremlin.structure Graph)
           (org.umlg.sqlg SqlgPlugin)
           (org.umlg.sqlg.structure SqlgGraph)
           (org.umlg.sqlg.structure.ds JNDIDataSource)
           (org.apache.tinkerpop.gremlin.structure.util GraphFactory)
           (java.util Map Properties)))

(def ^{:doc "Load configuration from properties files.
            Delegates to java-properties.core/load-config."}
  load-config jconf/load-config)

(def ^:private type-aliases
  "Other names accepted for a database type."
  {:sqlserver :mssql, :postgres :postgresql})

(defn- jdbc-url
  "Builds a JDBC URL from the parts of a database parameter map. Throws a
   ::missing-config error naming the first part that is absent or blank."
  [{:keys [type host port name] :as params}]
  (doseq [part [:type :host :port :name]]
    (let [value (get params part)]
      (when (or (nil? value) (and (string? value) (str/blank? value)))
        (throw (ex-info (format (str "db-config needs either :url (a complete JDBC URL) or all of "
                                     ":type, :host, :port and :name; %s is missing.")
                                part)
                        {:type ::missing-config :key part})))))
  (let [type (keyword (clojure.core/name type))
        type (get type-aliases type type)]
    (if (= :mssql type)
      (format "jdbc:sqlserver://%s:%s;databaseName=%s" host port name)
      (format "jdbc:%s://%s:%s/%s" (clojure.core/name type) host port name))))

(defn db-config
  "Creates a Configuration object from a map of database parameters.

   Expected keys:
     :url  - Complete JDBC URL, e.g. \"jdbc:h2:mem:sample\". When present it is
             used as is and :type, :host, :port and :name are ignored.
     :type - Database type, string or keyword (e.g. \"postgresql\", :mssql).
             postgres and sqlserver are accepted as other names for
             postgresql and mssql.
     :host - Database host
     :port - Database port
     :name - Database name
     :user - Database username. Required by sqlg.
     :pass - Database password. Required by sqlg; may be the empty string.

   Returns an Apache Commons Configuration object ready for use with SqlgGraph."
  ^Configuration [{:keys [url user pass] :as params}]
  (let [conf (doto (BaseConfiguration.)
               (.addProperty "jdbc.url" (or url (jdbc-url params))))]
    (when user (.addProperty conf "jdbc.username" (str user)))
    (when pass (.addProperty conf "jdbc.password" (str pass)))
    conf))

(defn config->clj
  "Converts an Apache Commons Configuration object to a Clojure map.
   
   Parameters:
     cf - The Configuration object to convert
   
   Returns a map of configuration properties."
  [^Configuration cf]
  (into {} (ConfigurationConverter/getMap cf)))

;; dialects and versions

(def ^:private dialects
  "The databases sqlg has a dialect for. :prefix recognises a JDBC URL,
   :probe is a URL used to ask sqlg whether the dialect is on the classpath."
  {:postgresql {:artifact "sqlg-postgres-dialect"    :prefix "jdbc:postgresql:" :probe "jdbc:postgresql://localhost/x"}
   :mysql      {:artifact "sqlg-mysql-dialect"       :prefix "jdbc:mysql:"      :probe "jdbc:mysql://localhost/x"}
   :mariadb    {:artifact "sqlg-mariadb-dialect"     :prefix "jdbc:mariadb:"    :probe "jdbc:mariadb://localhost/x"}
   :hsqldb     {:artifact "sqlg-hsqldb-dialect"      :prefix "jdbc:hsqldb:"     :probe "jdbc:hsqldb:mem:x"}
   :h2         {:artifact "sqlg-h2-dialect"          :prefix "jdbc:h2:"         :probe "jdbc:h2:mem:x"}
   :mssql      {:artifact "sqlg-mssqlserver-dialect" :prefix "jdbc:sqlserver:"  :probe "jdbc:sqlserver://localhost"}})

(def ^:private last-mssql-version
  "Upstream released no MSSQL dialect after this version."
  "3.0.4")

(defn artifact-version
  "Returns the version of an org.umlg artifact on the classpath, e.g.
   (artifact-version \"sqlg-core\"), or nil when it is absent or its version
   cannot be read (repackaged jars can lose that information)."
  [artifact-id]
  (when-let [resource (io/resource (str "META-INF/maven/org.umlg/" artifact-id "/pom.properties"))]
    (with-open [in (io/input-stream resource)]
      (.getProperty (doto (Properties.) (.load in)) "version"))))

(defn sqlg-version
  "Returns the version of sqlg on the classpath, or nil when it cannot be read."
  []
  (artifact-version "sqlg-core"))

(defn- plugin-for
  "Returns sqlg's dialect plugin for a JDBC URL, or nil when no dialect on the
   classpath handles it."
  [^String url]
  (try (SqlgPlugin/load url)
       (catch Exception _ nil)))

(defn available-dialects
  "Returns the set of database types whose sqlg dialect is on the classpath,
   out of #{:postgresql :mysql :mariadb :hsqldb :h2 :mssql}."
  []
  (set (for [[type {:keys [probe]}] dialects
             :when (plugin-for probe)]
         type)))

(defn- url->type
  "Returns the database type a JDBC URL belongs to, or nil if sqlg has no
   dialect for it."
  [url]
  (some (fn [[type {:keys [prefix]}]] (when (str/starts-with? (str url) prefix) type))
        dialects))

(defn- version-vector [version]
  (mapv #(Long/parseLong %) (re-seq #"\d+" version)))

(defn dialect-dependency
  "Returns the dependency to add for a database type, matched to the sqlg
   version on the classpath.

   type is a keyword or string: postgresql (or postgres), mysql, mariadb,
   hsqldb, h2, mssql (or sqlserver).

   Returns a map:
     :type     - the normalised type keyword
     :artifact - e.g. \"org.umlg/sqlg-postgres-dialect\"
     :version  - the version to use, or nil when sqlg's version cannot be read
     :lein     - the line for Leiningen's :dependencies
     :deps-edn - the entry for deps.edn's :deps
     :note     - a caveat, or nil"
  [type]
  (let [type' (when (or (keyword? type) (string? type)) (keyword (name type)))
        type' (get type-aliases type' type')
        {:keys [artifact]} (or (get dialects type')
                               (throw (ex-info (str "sqlg has no dialect for database type " (pr-str type)
                                                    ". Known types: " (str/join ", " (sort (map name (keys dialects)))))
                                               {:type type})))
        sqlg     (sqlg-version)
        capped?  (and (= type' :mssql) sqlg
                      (pos? (compare (version-vector sqlg) (version-vector last-mssql-version))))
        version  (if capped? last-mssql-version sqlg)
        shown    (or version "<your sqlg version>")
        artifact (str "org.umlg/" artifact)]
    {:type     type'
     :artifact artifact
     :version  version
     :lein     (format "[%s \"%s\"]" artifact shown)
     :deps-edn (format "%s {:mvn/version \"%s\"}" artifact shown)
     :note     (cond
                 capped?
                 (format (str "Upstream released no MSSQL dialect after %s. Using it with sqlg %s is untested, "
                              "and opening the graph needs {:allow-version-mismatch? true}.")
                         last-mssql-version sqlg)
                 (nil? sqlg)
                 "The sqlg version on the classpath could not be read; use the version of your sqlg-core.")}))

(defn version-mismatch
  "Given a map of artifact id to version, returns nil when the known versions
   agree, else the map of the known (non-nil) entries. Entries whose version
   is nil are ignored: a version that cannot be read is not a mismatch."
  [versions]
  (let [known (into {} (filter (comp some? val)) versions)]
    (when (> (count (set (vals known))) 1)
      known)))

(defn- classpath-versions
  "The versions of sqlg-core, the connection pool and the dialect for url."
  [url]
  (let [pool    (if (io/resource "META-INF/maven/org.umlg/sqlg-hikari/pom.properties") "sqlg-hikari" "sqlg-c3p0")
        dialect (some-> (url->type url) dialects :artifact)]
    (cond-> {"sqlg-core" (sqlg-version)
             pool        (artifact-version pool)}
      dialect (assoc dialect (artifact-version dialect)))))

(defn- missing-config [key]
  (ex-info (format (str "sqlg configuration has no %s. sqlg needs jdbc.url, jdbc.username and jdbc.password; "
                        "with db-config pass :url (or :type, :host, :port, :name), :user and :pass. "
                        "The password may be an empty string.")
                   key)
           {:type ::missing-config :key key}))

(defn- missing-dialect [url]
  (let [dependency (some-> (url->type url) dialect-dependency)]
    (ex-info (if dependency
               (format (str "No sqlg dialect on the classpath for %s. New project: add %s (Leiningen) "
                            "or %s (deps.edn). "
                            "Existing database created with sqlg-clj 0.1.0 (sqlg 3.0.1): pin sqlg-core, sqlg-c3p0 "
                            "and the dialect to 3.0.1 first, then upgrade sqlg on purpose. "
                            "See README, \"Migrating from 0.1.0\".")
                       url (:lein dependency) (:deps-edn dependency))
               (format "No sqlg dialect on the classpath for %s, and sqlg-clj knows no dialect for this database." url))
             {:type ::missing-dialect :url url :dependency dependency})))

(defn- mismatched-versions [versions]
  (ex-info (format (str "The sqlg artifacts on the classpath have different versions: %s. "
                        "Pin all of them to one version in your project "
                        "(Leiningen: list them in :managed-dependencies; deps.edn: list them as top-level :deps), "
                        "or pass {:allow-version-mismatch? true} if the mix is deliberate.")
                   (str/join ", " (map (fn [[artifact version]] (str artifact " " version)) (sort versions))))
           {:type ::version-mismatch :versions versions}))

(defn check-config!
  "Checks a Configuration before a SqlgGraph is opened with it and returns it.
   Throws ex-info, with :type in its ex-data, when:
     ::missing-config   - jdbc.url or jdbc.username is absent or blank, or
                          jdbc.password is absent (:key)
     ::missing-dialect  - no dialect on the classpath handles the URL (:url, :dependency)
     ::version-mismatch - sqlg-core, the pool and the dialect differ in version (:versions)

   opts:
     :allow-version-mismatch? - skip the version comparison

   Versions that cannot be read are not compared. JNDI URLs are left to sqlg:
   the data source they name carries its own credentials."
  (^Configuration [conf] (check-config! conf nil))
  (^Configuration [^Configuration conf {:keys [allow-version-mismatch?]}]
   (let [url (.getString conf "jdbc.url")]
     (when (str/blank? url)
       (throw (missing-config "jdbc.url")))
     (when-not (JNDIDataSource/isJNDIUrl url)
       ;; The username must say something; the password may be empty.
       (when (str/blank? (.getString conf "jdbc.username"))
         (throw (missing-config "jdbc.username")))
       (when-not (.containsKey conf "jdbc.password")
         (throw (missing-config "jdbc.password")))
       (when-not (plugin-for url)
         (throw (missing-dialect url)))
       (when-not allow-version-mismatch?
         (when-let [versions (version-mismatch (classpath-versions url))]
           (throw (mismatched-versions versions)))))
     conf)))

(defn graph
  "Creates a SqlgGraph instance from a Configuration.

   Parameters:
     config - An Apache Commons Configuration object (typically created with db-config)
     opts   - Optional map; see check-config!

   The configuration is checked with check-config! first.
   Returns a Graph instance with the specified configuration."
  (^Graph [config] (graph config nil))
  (^Graph [^Configuration config opts]
   (SqlgGraph/open (check-config! config opts))))

(defn open-graph
  "Opens the graph a configuration describes.

   Parameters:
     conf - One of:
            - Apache Commons Configuration object (opens a SqlgGraph)
            - Clojure map of configuration options, opened through TinkerPop's
              GraphFactory; its \"gremlin.graph\" entry names the graph class
            - String path to a configuration file, opened the same way

   A graph other than SqlgGraph opens only if the configuration names it and
   its library is on the classpath.

   A SqlgGraph configuration given as a Configuration, a map or a properties
   file is checked with check-config! first; opts is passed to it. YAML and
   XML files (.yaml, .yml, .xml) are handed to GraphFactory unchecked; every
   other file is read as properties, as GraphFactory itself does.

   Anything else throws ex-info with :type ::unsupported-config.

   Returns a Graph instance with the specified configuration."
  ([conf] (open-graph conf nil))
  ([conf opts]
   (let [sqlg? #(= (.getName SqlgGraph) %)]
     (cond
       (instance? Configuration conf)
       (graph conf opts)

       (instance? Map conf)
       (do
         (when (sqlg? (get conf Graph/GRAPH))
           (check-config! (MapConfiguration. ^Map conf) opts))
         (GraphFactory/open ^Map conf))

       ;; GraphFactory reads YAML and XML files itself; those are not checked.
       (clojure.core/and (string? conf) (re-find #"(?i)\.(ya?ml|xml)$" conf))
       (GraphFactory/open ^String conf)

       ;; GraphFactory reads every other file as properties, so do the same
       ;; here in order to check the configuration before sqlg sees it.
       (string? conf)
       (let [^Configuration file-conf (.properties (Configurations.) (io/file conf))]
         (when (sqlg? (.getString file-conf Graph/GRAPH))
           (check-config! file-conf opts))
         (GraphFactory/open file-conf))

       :else
       (throw (ex-info (str "open-graph needs a Configuration, a map of configuration options or a path to a "
                            "configuration file; got " (if (nil? conf) "nil" (.getName (class conf))) ".")
                       {:type ::unsupported-config :value conf}))))))
