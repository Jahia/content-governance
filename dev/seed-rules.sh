#!/usr/bin/env bash
# Creates the domain folders and a rule of each rule type under the system site, through GraphQL, with the
# severities that Jahia ships: the defaults of the check properties. Each folder and each rule has an English and a
# French title. A node that exists is left as it is, so the script runs again safely; remove a rule to seed it again
# with the checks of a newer rule type. The folders of the first level are the tabs of the panel, in this order.
#
#   dev/seed-rules.sh <base-url>        JAHIA_USER and JAHIA_PASSWORD override root / root1234
set -euo pipefail

BASE="${1:?usage: dev/seed-rules.sh <base-url>}"
BASE="${BASE%/}"
ROOT=/sites/systemsite/contents/content-governance
EXISTS='query($p:String!){jcr{nodeByPath(path:$p){uuid}}}'
ADD='mutation($parent:String!,$name:String!,$type:String!,$props:[InputJCRProperty]){jcr{addNode(parentPathOrId:$parent,name:$name,primaryNodeType:$type,properties:$props){uuid}}}'

gql() {
    curl -sS -u "${JAHIA_USER:-root}:${JAHIA_PASSWORD:-root1234}" -H 'Content-Type: application/json' \
        -H "Origin: $BASE" "$BASE/modules/graphql" -d "$1"
}

# ensure <parent> <name> <type> [properties as a JSON array of InputJCRProperty]
ensure() {
    local parent="$1" name="$2" type="$3" props="${4:-[]}" body exists answer
    body=$(jq -nc --arg q "$EXISTS" --arg p "$parent/$name" '{query: $q, variables: {p: $p}}')
    exists=$(gql "$body" | jq -r '.data.jcr.nodeByPath.uuid // empty')
    if [ -n "$exists" ]; then
        echo "exists   $parent/$name"
        return
    fi
    body=$(jq -nc --arg q "$ADD" --arg parent "$parent" --arg name "$name" --arg type "$type" --argjson props "$props" \
        '{query: $q, variables: {parent: $parent, name: $name, type: $type, props: $props}}')
    answer=$(gql "$body")
    if [ -z "$(jq -r '.data.jcr.addNode.uuid // empty' <<<"$answer")" ]; then
        echo "failed   $parent/$name: $answer" >&2
        exit 1
    fi
    echo "created  $parent/$name"
}

# title <title> <French title>
title() {
    jq -nc --arg title "$1" --arg titleFr "$2" '[
        {name: "jcr:title", value: $title, language: "en"},
        {name: "jcr:title", value: $titleFr, language: "fr"}]'
}

# rule <title> <French title> [settings as a JSON array]
rule() {
    jq -nc --arg title "$1" --arg titleFr "$2" --argjson more "${3:-[]}" '[
        {name: "jcr:title", value: $title, language: "en"},
        {name: "jcr:title", value: $titleFr, language: "fr"}] + $more'
}

# folder <parent> <name> <title> <French title>
folder() {
    ensure "$1" "$2" jnt:contentFolder "$(title "$3" "$4")"
}

folder /sites/systemsite/contents content-governance 'Content governance' 'Gouvernance du contenu'
folder "$ROOT" writing 'Writing' 'Rédaction'
folder "$ROOT" seo-geo 'SEO & GEO' 'SEO et GEO'
folder "$ROOT" accessibility 'Accessibility' 'Accessibilité'
folder "$ROOT" performance 'Performance' 'Performance'

props=$(rule 'Every visitor can read and use the page' 'Chaque visiteur peut lire et utiliser la page')
ensure "$ROOT/accessibility" axe contentgovernance:axeRule "$props"
props=$(rule 'The page has one h1 and names its language' 'La page a un seul h1 et nomme sa langue')
ensure "$ROOT/accessibility" page-html contentgovernance:pageHtmlRule "$props"
props=$(rule 'Rich texts describe their images, links, frames and tables' \
    'Les textes riches décrivent leurs images, liens, cadres et tableaux')
ensure "$ROOT/accessibility" rich-text contentgovernance:richTextRule "$props"

props=$(rule 'Titles have 30 to 60 characters, meta descriptions 50 to 160' \
    'Les titres ont 30 à 60 caractères, les méta-descriptions 50 à 160')
ensure "$ROOT/seo-geo" seo-metadata contentgovernance:seoMetadataRule "$props"
props=$(rule 'The page has its robots, Open Graph, canonical and JSON-LD tags' \
    'La page a ses balises robots, Open Graph, canonique et JSON-LD')
ensure "$ROOT/seo-geo" seo-tags contentgovernance:seoTagsRule "$props"
props=$(rule 'The site publishes a valid sitemap' 'Le site publie un sitemap valide')
ensure "$ROOT/seo-geo" sitemap contentgovernance:sitemapRule "$props"
props=$(rule 'The site serves an llms.txt, and a robots.txt that names the AI crawlers' \
    'Le site sert un llms.txt, et un robots.txt qui nomme les robots d’IA')
ensure "$ROOT/seo-geo" geo-site contentgovernance:geoSiteRule "$props"
props=$(rule 'AI assistants can read the text and the date of the page' \
    'Les assistants IA peuvent lire le texte et la date de la page')
ensure "$ROOT/seo-geo" geo-page contentgovernance:geoPageRule "$props"

props=$(rule 'Write short sentences and paragraphs, under h2 headings' \
    'Écrivez des phrases et des paragraphes courts, sous des titres h2')
ensure "$ROOT/writing" readability contentgovernance:readabilityRule "$props"
props=$(rule 'Links say where they go, never click here or read more' \
    'Les liens disent où ils mènent, jamais click here ou read more' \
    '[{"name": "properties", "values": ["text", "jcr:title"]}, {"name": "pattern", "value": "(?i)\\b(click here|read more|learn more)\\b"}]')
ensure "$ROOT/writing" vague-calls-to-action contentgovernance:regexpRule "$props"
props=$(rule 'Say what the product does, not that it is leading or innovative' \
    'Dites ce que fait le produit, pas qu’il est leading ou innovative' \
    '[{"name": "properties", "values": ["text", "jcr:title"]}, {"name": "pattern", "value": "(?i)\\b(leading|innovative)\\b"}]')
ensure "$ROOT/writing" marketing-words contentgovernance:regexpRule "$props"
props=$(rule 'Replace placeholder text, such as lorem ipsum or TODO, before publishing' \
    'Remplacez le texte provisoire, comme lorem ipsum ou TODO, avant de publier' \
    '[{"name": "properties", "values": ["jcr:title", "jcr:description", "text", "teaser", "body", "intro"]}, {"name": "pattern", "value": "(?i:lorem ipsum)|\\bTODO\\b|\\bFIXME\\b"}]')
ensure "$ROOT/writing" placeholder-text contentgovernance:regexpRule "$props"
props=$(rule 'Translate the page into every language of the site' 'Traduisez la page dans chaque langue du site')
ensure "$ROOT/writing" translations contentgovernance:translationsRule "$props"

props=$(rule 'Links work, link pages through Jahia and use https://' \
    'Les liens fonctionnent, lient les pages par Jahia et utilisent https://')
ensure "$ROOT/performance" links contentgovernance:linksRule "$props"
props=$(rule 'Visitors see no technical key of a template' 'Les visiteurs ne voient aucune clé technique d’un template')
ensure "$ROOT/performance" template-labels contentgovernance:templateLabelsRule "$props"
props=$(rule 'The page downloads only the images, embeds, scripts and fonts it needs' \
    'La page ne télécharge que les images, intégrations, scripts et polices dont elle a besoin')
ensure "$ROOT/performance" ecodesign contentgovernance:ecodesignRule "$props"

# A site rule applies to its own site only: one in Digitall, when the site exists. Its folder writing merges with the
# one of the system site, so the rule shows in the tab Writing.
SITE=/sites/digitall/contents
body=$(jq -nc --arg q "$EXISTS" --arg p "$SITE" '{query: $q, variables: {p: $p}}')
if [ -n "$(gql "$body" | jq -r '.data.jcr.nodeByPath.uuid // empty')" ]; then
    folder "$SITE" content-governance 'Content governance' 'Gouvernance du contenu'
    folder "$SITE/content-governance" writing 'Writing' 'Rédaction'
    props=$(rule 'Digitall: a title says more than About' 'Digitall : un titre dit plus que About' \
        '[{"name": "match", "value": "major"}, {"name": "properties", "values": ["jcr:title"]}, {"name": "pattern", "value": "(?i)\\babout\\b"}]')
    ensure "$SITE/content-governance/writing" about-in-titles contentgovernance:regexpRule "$props"
fi
