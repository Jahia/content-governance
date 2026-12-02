---
id: seo.metadataMismatch
evaluator: seo.metadataMismatch
checkType: CODE
subdomain: seo
severity: moderate
fixer: developer
label:
  en: "Metadata that agree"
  fr: "Métadonnées cohérentes"
title:
  en:
    one: "The metadata of the page disagree on {{count}} point"
    other: "The metadata of the page disagree on {{count}} points"
  fr:
    one: "Les métadonnées de la page se contredisent sur {{count}} point"
    other: "Les métadonnées de la page se contredisent sur {{count}} points"
advice:
  fr: "Faites décrire la même page aux balises Open Graph, au lien canonique et aux blocs JSON-LD, avec le même type, le même titre et la même URL. Sinon, un moteur de recherche ou un réseau social choisit l'une des sources."
---
Make the Open Graph tags, the canonical link and the JSON-LD blocks describe the same page, with the same type, title and URL. Otherwise a search engine or a social network picks one of the sources.
