(ns theme-store.core-test
  (:require [clojure.test :refer [deftest is testing]]
            [theme-store.core :as theme]))

(def sample
  {:name "sample"
   :variant :dark
   :palette (into {} (map-indexed (fn [i k] [k (format "#%06x" i)])
                                  (sort theme/base16-keys)))})

(deftest resolution
  (let [t (theme/resolve-theme sample)]
    (is (= "dark" (:variant t)))
    (is (= (get-in t [:palette :base0D]) (get-in t [:semantic :accent])))
    (is (= 16 (count (:ansi t))))
    (is (= (get-in t [:palette :base08]) (get-in t [:ansi 1]))))
  (is (= "#abcdef"
         (get-in (theme/resolve-theme (assoc-in sample [:palette :base0D] "#ABCDEF"))
                 [:semantic :accent])))
  (is (= (get-in sample [:palette :base0B])
         (get-in (theme/resolve-theme (assoc sample :semantic {:accent :base0B}))
                 [:semantic :accent]))))

(deftest validation
  (is (thrown? Exception (theme/resolve-theme (update sample :palette dissoc :base00))))
  (is (thrown? Exception (theme/resolve-theme (assoc-in sample [:palette :base00] "bad"))))
  (is (thrown? Exception (theme/resolve-theme (assoc sample :semantic {:accent :base99}))))
  (is (thrown? Exception (theme/resolve-theme (assoc sample :name "../bad"))))
  (is (thrown? Exception (theme/catalog [sample sample]))))

(deftest serialization
  (let [a (theme/artifacts (theme/catalog [sample]))]
    (is (contains? a "dist/themes.json"))
    (is (re-find #"--accent:" (get a "dist/css/sample.css")))
    (is (= a (theme/artifacts (theme/catalog [sample]))))))
