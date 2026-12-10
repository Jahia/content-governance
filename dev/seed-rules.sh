#!/usr/bin/env bash
# Creates the domain folders and one rule of each rule type under the system site, through GraphQL, with the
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

# rule <title> <advice> <French title> <French advice> [settings as a JSON array]
rule() {
    jq -nc --arg title "$1" --arg advice "$2" --arg titleFr "$3" --arg adviceFr "$4" --argjson more "${5:-[]}" '[
        {name: "jcr:title", value: $title, language: "en"},
        {name: "advice", value: $advice, language: "en"},
        {name: "jcr:title", value: $titleFr, language: "fr"},
        {name: "advice", value: $adviceFr, language: "fr"}] + $more'
}

# folder <parent> <name> <title> <French title>
folder() {
    ensure "$1" "$2" jnt:contentFolder "$(title "$3" "$4")"
}

folder /sites/systemsite/contents content-governance 'Content governance' 'Gouvernance du contenu'
folder "$ROOT" accessibility 'Accessibility' 'Accessibilité'
folder "$ROOT" seo-geo 'SEO & GEO' 'SEO et GEO'
folder "$ROOT" writing 'Writing' 'Rédaction'
folder "$ROOT" site-health 'Site health' 'Santé du site'

props=$(rule 'Accessibility of the rendered page' 'Fix what axe-core reports, starting with the major issues.' \
    'Accessibilité de la page rendue' 'Corrigez ce que signale axe-core, en commençant par les problèmes majeurs.')
ensure "$ROOT/accessibility" axe contentgovernance:axeRule "$props"
props=$(rule 'Headings and language of the page' 'Keep one h1 on the page, and make its lang attribute name the language of its content.' \
    'Titres et langue de la page' 'Gardez un seul h1 sur la page, et faites nommer à son attribut lang la langue de son contenu.')
ensure "$ROOT/accessibility" page-html contentgovernance:pageHtmlRule "$props"
props=$(rule 'Accessible rich texts' 'Fix the images, links, frames, tables and headings of the rich texts.' \
    'Textes riches accessibles' 'Corrigez les images, liens, cadres, tableaux et titres des textes riches.')
ensure "$ROOT/accessibility" rich-text contentgovernance:richTextRule "$props"

props=$(rule 'Title and meta description' 'Write a title of 30 to 60 characters and a meta description of 50 to 160 characters.' \
    'Titre et méta-description' 'Écrivez un titre de 30 à 60 caractères et une méta-description de 50 à 160 caractères.')
ensure "$ROOT/seo-geo" seo-metadata contentgovernance:seoMetadataRule "$props"
props=$(rule 'Tags of the page' 'Forward the issues on the robots, Open Graph, canonical and JSON-LD tags to the developer of the template.' \
    'Balises de la page' 'Transmettez les problèmes des balises robots, Open Graph, canonique et JSON-LD au développeur du template.')
ensure "$ROOT/seo-geo" seo-tags contentgovernance:seoTagsRule "$props"
props=$(rule 'Valid sitemap' 'Set the root URL of the site in its sitemap settings.' \
    'Sitemap valide' 'Renseignez l’URL racine du site dans ses réglages de sitemap.')
ensure "$ROOT/seo-geo" sitemap contentgovernance:sitemapRule "$props"
props=$(rule 'robots.txt and llms.txt' 'Serve a robots.txt that names the AI crawlers, and an llms.txt.' \
    'robots.txt et llms.txt' 'Servez un robots.txt qui nomme les robots d’IA, et un llms.txt.')
ensure "$ROOT/seo-geo" geo-site contentgovernance:geoSiteRule "$props"
props=$(rule 'Page read by AI assistants' 'Render the text on the server and publish the modification date of the page.' \
    'Page lue par les assistants IA' 'Rendez le texte côté serveur et publiez la date de modification de la page.')
ensure "$ROOT/seo-geo" geo-page contentgovernance:geoPageRule "$props"

props=$(rule 'Readable text' 'Write short sentences and paragraphs, split the text with h2 headings, and give the page enough text.' \
    'Texte lisible' 'Écrivez des phrases et des paragraphes courts, découpez le texte par des titres h2, et donnez assez de texte à la page.')
ensure "$ROOT/writing" readability contentgovernance:readabilityRule "$props"
props=$(rule 'Forbidden terms' 'Replace a vague call to action with words that say where the link goes.' \
    'Termes interdits' 'Remplacez un appel à l’action vague par des mots qui disent où mène le lien.' \
    '[{"name": "properties", "values": ["text", "jcr:title"]}, {"name": "pattern", "value": "(?i)\\b(click here|read more|learn more|leading|innovative)\\b"}]')
ensure "$ROOT/writing" forbidden-terms contentgovernance:regexpRule "$props"
props=$(rule 'Placeholder text' 'Replace the placeholder text, such as lorem ipsum or TODO, with the final text.' \
    'Texte provisoire' 'Remplacez le texte provisoire, comme lorem ipsum ou TODO, par le texte final.' \
    '[{"name": "properties", "values": ["jcr:title", "jcr:description", "text", "teaser", "body", "intro"]}, {"name": "pattern", "value": "(?i:lorem ipsum)|\\bTODO\\b|\\bFIXME\\b"}]')
ensure "$ROOT/writing" placeholder-text contentgovernance:regexpRule "$props"
props=$(rule 'Complete translations' 'Translate the content of the page into every active language of the site.' \
    'Traductions complètes' 'Traduisez le contenu de la page dans chaque langue active du site.')
ensure "$ROOT/writing" translations contentgovernance:translationsRule "$props"

props=$(rule 'Working links' 'Fix the broken links, link to the pages of the site through Jahia, and use https://.' \
    'Liens valides' 'Corrigez les liens cassés, liez les pages du site par Jahia, et utilisez https://.')
ensure "$ROOT/site-health" links contentgovernance:linksRule "$props"
props=$(rule 'Labels of the templates' 'Forward the technical keys that visitors see to the developer of the template.' \
    'Libellés des templates' 'Transmettez les clés techniques que voient les visiteurs au développeur du template.')
ensure "$ROOT/site-health" template-labels contentgovernance:templateLabelsRule "$props"
props=$(rule 'Light pages' 'Reduce what the page downloads and shows: images, embeds, scripts and fonts.' \
    'Pages légères' 'Réduisez ce que la page télécharge et affiche : images, intégrations, scripts et polices.')
ensure "$ROOT/site-health" ecodesign contentgovernance:ecodesignRule "$props"

# A site rule applies to its own site only: one in Digitall, when the site exists. Its folder writing merges with the
# one of the system site, so the rule shows in the tab Writing.
SITE=/sites/digitall/contents
body=$(jq -nc --arg q "$EXISTS" --arg p "$SITE" '{query: $q, variables: {p: $p}}')
if [ -n "$(gql "$body" | jq -r '.data.jcr.nodeByPath.uuid // empty')" ]; then
    folder "$SITE" content-governance 'Content governance' 'Gouvernance du contenu'
    folder "$SITE/content-governance" writing 'Writing' 'Rédaction'
    props=$(rule 'Digitall: the word About in titles' 'Use a more specific title than About.' \
        'Digitall : le mot About dans les titres' 'Utilisez un titre plus précis que About.' \
        '[{"name": "match", "value": "major"}, {"name": "properties", "values": ["jcr:title"]}, {"name": "pattern", "value": "(?i)\\babout\\b"}]')
    ensure "$SITE/content-governance/writing" about-in-titles contentgovernance:regexpRule "$props"
fi
