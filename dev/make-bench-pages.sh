#!/usr/bin/env bash
# Creates /sites/digitall/home/cg2-bench and its child pages p0000, p0001 and so on, through GraphQL. Page n has the
# jcr:title "Bench page <n>", the template "home", a jcr:description of n % 200 characters that never ends with a
# space (none when 0), and a jnt:bigText child "text" that says "click here" when n % 3 == 0. The other sentences
# avoid every term of the vague-calls-to-action and marketing-words patterns of dev/seed-rules.sh. A page that exists
# is left as it is.
#
#   dev/make-bench-pages.sh <base-url> [count]   1000 pages by default
#   JAHIA_USER and JAHIA_PASSWORD override root / root1234
set -euo pipefail

BASE="${1:?usage: dev/make-bench-pages.sh <base-url> [count]}"
BASE="${BASE%/}"
COUNT="${2:-1000}"
PARENT=/sites/digitall/home
ROOT="$PARENT/cg2-bench"
TEMPLATE=home
BATCH=100
FILLER="Bench description of a page that the issue store measures, with plain words only. "

gql() {
    jq -nc --arg q "$1" --argjson v "$2" '{query: $q, variables: $v}' \
        | curl -sS -u "${JAHIA_USER:-root}:${JAHIA_PASSWORD:-root1234}" -H 'Content-Type: application/json' \
            -H "Origin: $BASE" "$BASE/modules/graphql" -d @-
}

check() {
    if jq -e '.errors' <<<"$1" >/dev/null; then
        echo "GraphQL error: $(jq -c '.errors' <<<"$1")" >&2
        exit 1
    fi
}

answer=$(gql 'query($p:String!){jcr{nodeByPath(path:$p){uuid}}}' "$(jq -nc --arg p "$ROOT" '{p: $p}')")
if [ -z "$(jq -r '.data.jcr.nodeByPath.uuid // empty' <<<"$answer" 2>/dev/null)" ]; then
    answer=$(gql 'mutation($parent:String!,$template:String!){jcr{addNode(parentPathOrId:$parent,name:"cg2-bench",primaryNodeType:"jnt:page",properties:[{name:"jcr:title",value:"Bench",language:"en"},{name:"j:templateName",value:$template}]){uuid}}}' \
        "$(jq -nc --arg parent "$PARENT" --arg template "$TEMPLATE" '{parent: $parent, template: $template}')")
    check "$answer"
    echo "created  $ROOT"
fi

answer=$(gql 'query($p:String!){jcr{nodeByPath(path:$p){children(typesFilter:{types:["jnt:page"]}){nodes{name}}}}}' \
    "$(jq -nc --arg p "$ROOT" '{p: $p}')")
check "$answer"
existing=$(jq -c '[.data.jcr.nodeByPath.children.nodes[].name]' <<<"$answer")

for ((start = 0; start < COUNT; start += BATCH)); do
    end=$((start + BATCH < COUNT ? start + BATCH : COUNT))
    nodes=$(jq -nc --argjson existing "$existing" --arg root "$ROOT" --arg template "$TEMPLATE" \
        --arg filler "$FILLER" --argjson start "$start" --argjson end "$end" '
        ($filler * 3) as $long
        | [range($start; $end) as $n
           | ("p" + ($n | tostring | ("000" + .)[-4:])) as $name
           | select($existing | index($name) | not)
           | ($long[0:($n % 200)] | if endswith(" ") then .[0:-1] + "." else . end) as $description
           | {parentPathOrId: $root, name: $name, primaryNodeType: "jnt:page",
              properties: ([{name: "jcr:title", value: "Bench page \($n)", language: "en"},
                            {name: "j:templateName", value: $template}]
                           + (if $n % 200 == 0 then [] else
                              [{name: "jcr:description", value: $description, language: "en"}] end)),
              children: [{name: "text", primaryNodeType: "jnt:bigText",
                          properties: [{name: "text", language: "en", value:
                            (if $n % 3 == 0 then "<p>To read the annual report, click here.</p>"
                             else "<p>This paragraph describes the bench page in plain words.</p>" end)}]}]}]')
    count=$(jq 'length' <<<"$nodes")
    if [ "$count" -eq 0 ]; then
        continue
    fi
    answer=$(gql 'mutation($nodes:[InputJCRNodeWithParent]!){jcr{addNodesBatch(nodes:$nodes){uuid}}}' "$(jq -nc --argjson nodes "$nodes" '{nodes: $nodes}')")
    check "$answer"
    echo "created  $count pages from p$(printf '%04d' "$start")"
done
echo "done     $ROOT"
