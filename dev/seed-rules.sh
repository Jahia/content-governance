#!/usr/bin/env bash
# Creates the domain folders and one rule of each rule type under the system site, through GraphQL.
# A node that exists is left as it is, so the script runs again safely.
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

# rule <label> <advice> [checks and other properties as a JSON array]
rule() {
    jq -nc --arg label "$1" --arg advice "$2" --argjson more "${3:-[]}" '[
        {name: "label", value: $label, language: "en"},
        {name: "advice", value: $advice, language: "en"}] + $more'
}

ensure /sites/systemsite/contents content-governance jnt:contentFolder
for domain in editorial seo accessibility ecodesign; do
    ensure "$ROOT" "$domain" jnt:contentFolder
done

props=$(rule 'Forbidden terms' 'Replace a vague call to action with words that say where the link goes.' \
    '[{"name": "match", "value": "major"}, {"name": "properties", "values": ["text", "jcr:title"]}, {"name": "pattern", "value": "(?i)\\b(click here|read more|learn more|leading|innovative)\\b"}]')
ensure "$ROOT/editorial" forbidden-terms contentgovernance:regexpRule "$props"
props=$(rule 'Meta description length' 'Write a meta description of 50 to 160 characters.' \
    '[{"name": "tooShort", "value": "major"}, {"name": "min", "value": "50"}, {"name": "tooLong", "value": "minor"}, {"name": "max", "value": "160"}]')
ensure "$ROOT/seo" meta-description-length contentgovernance:metaDescriptionLengthRule "$props"
props=$(rule 'Valid sitemap' 'Set the root URL of the site in its sitemap settings.' '[{"name": "invalidSitemap", "value": "major"}]')
ensure "$ROOT/seo" sitemap contentgovernance:sitemapRule "$props"
props=$(rule 'Accessibility' 'Fix what axe-core reports, starting with the major issues.' \
    '[{"name": "imageAlt", "value": "major"}, {"name": "linkName", "value": "major"}, {"name": "htmlHasLang", "value": "major"}, {"name": "documentTitle", "value": "minor"}, {"name": "colorContrast", "value": "minor"}]')
ensure "$ROOT/accessibility" axe contentgovernance:axeRule "$props"
props=$(rule 'Page weight' 'Reduce what the page downloads: images, scripts and fonts.' \
    '[{"name": "tooHeavy", "value": "minor"}, {"name": "maxBytes", "value": "1048576"}]')
ensure "$ROOT/ecodesign" page-weight contentgovernance:pageWeightRule "$props"
