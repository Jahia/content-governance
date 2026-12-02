---
id: geo.oneAddress
evaluator: geo.oneAddress
checkType: CODE
subdomain: geo.crawlers
severity: moderate
fixer: editor
label:
  en: "Each page answers at one address"
  fr: "Chaque page répond à une seule adresse"
title:
  en:
    one: "{{count}} address needs a fix"
    other: "{{count}} addresses need a fix"
  fr:
    one: "{{count}} adresse à corriger"
    other: "{{count}} adresses à corriger"
advice:
  fr: "Gardez une adresse par défaut par page et par langue, et faites pointer la balise canonique vers elle. Un robot qui voit deux adresses partage leurs citations."
---
Keep one default address for each page and language, and point the canonical tag to it. A crawler that sees two addresses splits their citations.
