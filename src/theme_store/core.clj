(ns theme-store.core
  (:require [cheshire.core :as json]
            [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.string :as str]))

(def base16-keys
  (set (map #(keyword (format "base%02X" %)) (range 16))))

(def semantic-defaults
  {:background :base00 :surface :base01 :selection :base02
   :border :base02 :inactive :base03 :muted :base04
   :foreground :base05 :accent :base0D :error :base08
   :warning :base0A :success :base0B :info :base0C})

;; ANSI order is black, red, green, yellow, blue, magenta, cyan, white.
;; Bright entries are deliberately explicit; not every Base16 palette
;; contains distinct bright versions of all six chromatic colors.
(def ansi-keys
  [:base00 :base08 :base0B :base0A :base0D :base0E :base0C :base05
   :base03 :base08 :base0B :base0A :base0D :base0E :base0C :base07])

(defn require! [ok message data]
  (when-not ok (throw (ex-info message data))))

(defn resolve-theme [{:keys [name variant palette semantic] :as definition}]
  (require! (and (string? name) (re-matches #"[a-z0-9][a-z0-9-]*" name))
            "Invalid theme name" {:name name})
  (require! (#{:dark :light} variant) "Invalid variant" {:name name :variant variant})
  (require! (= base16-keys (set (keys palette)))
            "Palette must contain exactly base00 through base0F" {:name name})
  (doseq [[k v] palette]
    (require! (and (string? v) (re-matches #"#[0-9a-fA-F]{6}" v))
              "Invalid hex color" {:theme name :key k :value v}))
  (require! (or (nil? semantic) (map? semantic)) "Invalid semantic map" {:name name})
  (let [palette (into (sorted-map) (map (fn [[k v]] [k (str/lower-case v)]) palette))
        roles (merge semantic-defaults semantic)
        resolved (into (sorted-map)
                       (for [[role reference] roles]
                         (do
                           (require! (and (keyword? role)
                                          (re-matches #"[a-z][a-z0-9-]*" (clojure.core/name role))
                                          (nil? (namespace role)))
                                     "Invalid semantic role" {:role role})
                           (require! (contains? palette reference)
                                     "Unknown palette reference" {:role role :reference reference})
                           [role (get palette reference)])))]
    (sorted-map :name name :variant (clojure.core/name variant)
                :palette palette :semantic resolved
                :ansi (mapv palette ansi-keys))))

(defn read-definitions []
  (let [files (sort-by #(.getName %) (filter #(and (.isFile %) (str/ends-with? (.getName %) ".edn"))
                                             (file-seq (io/file "themes"))))]
    (require! (seq files) "No theme definitions found" {})
    (mapv #(edn/read-string (slurp %)) files)))

(defn catalog [definitions]
  (let [themes (mapv resolve-theme definitions)
        names (mapv :name themes)]
    (require! (= (count names) (count (distinct names))) "Duplicate theme names" {:names names})
    (sorted-map :schemaVersion 1 :themes (into (sorted-map) (map (juxt :name identity) themes)))))

(defn css [theme]
  (str ":root {\n"
       (apply str (for [[role color] (:semantic theme)]
                    (str "  --" (name role) ": " color ";\n")))
       "}\n"))

(defn artifacts [catalog]
  (into (sorted-map "dist/themes.json" (str (json/generate-string catalog) "\n"))
        (for [[theme-name theme] (:themes catalog)]
          [(str "dist/css/" theme-name ".css") (css theme)])))

(defn generate! []
  (doseq [[path content] (artifacts (catalog (read-definitions)))]
    (io/make-parents path)
    (spit path content)
    (println "Generated" path)))

(defn check! []
  (let [expected (artifacts (catalog (read-definitions)))
        actual (set (map #(.getPath %) (filter #(.isFile %) (file-seq (io/file "dist")))))]
    (require! (= (set (keys expected)) actual)
              "Missing or stale generated files" {:expected (set (keys expected)) :actual actual})
    (doseq [[path content] expected]
      (require! (= content (slurp path)) "Generated file is outdated; run bb generate" {:path path}))
    (println "Generated artifacts are current.")))
