---
id: seo.structuredDataValid
evaluator: seo.structuredDataValid
checkType: CODE
subdomain: seo
severity: serious
fixer: developer
label:
  en: "Valid structured data"
  fr: "Données structurées valides"
title:
  en:
    one: "The structured data has {{count}} error"
    other: "The structured data has {{count}} errors"
  fr:
    one: "Les données structurées ont {{count}} erreur"
    other: "Les données structurées ont {{count}} erreurs"
advice:
  fr: "Corrigez chaque bloc JSON-LD illisible, et ajoutez les propriétés que les moteurs de recherche exigent pour son type. Sans elles, un moteur ignore le bloc ou n'affiche aucun résultat enrichi."
---
Fix each JSON-LD block that does not parse, and add the properties that search engines require for its type. Without them, a search engine ignores the block or shows no rich result.
