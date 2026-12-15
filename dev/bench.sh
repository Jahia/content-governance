#!/usr/bin/env bash
# Times the issue store on one site: an audit of every row of the site view, one main resource at a time, each
# timed until its server half stored its issues, reads, the rows, a second run that replaces the issues, the site
# audit, then a main resource audit and the submission of fabricated foreign issues. Run dev/seed-rules.sh first.
#
#   dev/bench.sh <base-url> <site-key>  JAHIA_USER and JAHIA_PASSWORD override root / root1234
set -euo pipefail

BASE="${1:?usage: dev/bench.sh <base-url> <site-key>}"
BASE="${BASE%/}"
SITE="${2:?usage: dev/bench.sh <base-url> <site-key>}"
LANGUAGE=en
GROUPS=/sites/systemsite/contents/content-governance
OUT=$(mktemp)
trap 'rm -f "$OUT"' EXIT

ISSUE='groupUuid checkId severity message origin target { nodeUuid property locator { key value } } data { key value }'
SITE_AUDIT='mutation($site:String!,$lang:String!){contentGovernance{auditSite(siteKey:$site,language:$lang){auditId issues{groupUuid} failedGroupUuids}}}'
ROW_PATHS='query($site:String!,$lang:String!,$offset:Int,$limit:Int){contentGovernance{mainResources(siteKey:$site,language:$lang,offset:$offset,limit:$limit){rows{path}}}}'
CLOSE="mutation(\$audit:String!,\$token:String!,\$failed:[String]){contentGovernance{submitForeignIssues(auditId:\$audit,token:\$token,issues:[],ranGroupUuids:[],failedGroupUuids:\$failed){groupUuid}}}"
PAGES='query($q:String!){jcr{nodesByQuery(query:$q,limit:3){nodes{path}}}}'
ROW="query(\$path:String!,\$lang:String!){contentGovernance{mainResource(path:\$path,language:\$lang){running{origin auditId} audits{origin auditId} issues{$ISSUE}}}}"
COUNTS='total mainResourceCount auditedCount counts{domain major minor}'
SITE_VIEW="query(\$site:String!,\$lang:String!,\$path:String,\$domain:String,\$offset:Int,\$limit:Int){contentGovernance{mainResources(siteKey:\$site,language:\$lang,pathContains:\$path,domain:\$domain,offset:\$offset,limit:\$limit){$COUNTS rows{uuid path state audits{origin auditId user timestamp} running{origin auditId user startedAt} counts{domain major minor}}}}}"
COUNTS_ONLY="query(\$site:String!,\$lang:String!){contentGovernance{mainResources(siteKey:\$site,language:\$lang,limit:1){$COUNTS}}}"
TABLE_PAGE=25
PAGE=1000
PAGE_AUDIT='mutation($path:String!,$lang:String!){contentGovernance{auditPage(path:$path,language:$lang){auditId foreignAudit{id token mainResourceUuid groups{uuid nodeType}}}}}'
SUBMIT="mutation(\$audit:String!,\$token:String!,\$issues:[InputContentGovernanceIssueInput]!,\$ran:[String]!){contentGovernance{submitForeignIssues(auditId:\$audit,token:\$token,issues:\$issues,ranGroupUuids:\$ran){$ISSUE}}}"
WAIT_LIMIT=120

# gql <query> <variables as JSON>: writes the answer to $OUT, prints the wall time in seconds
gql() {
    local body
    body=$(jq -nc --arg q "$1" --argjson v "$2" '{query: $q, variables: $v}')
    curl -sS -o "$OUT" -w '%{time_total}' -u "${JAHIA_USER:-root}:${JAHIA_PASSWORD:-root1234}" \
        -H 'Content-Type: application/json' -H "Origin: $BASE" "$BASE/modules/graphql" -d "$body"
    if jq -e '.errors' "$OUT" >/dev/null; then
        echo "GraphQL error: $(jq -c '.errors' "$OUT")" >&2
        exit 1
    fi
}

report() {
    printf '%-40s %8ss  %s\n' "$1" "$2" "$3"
}

vars() {
    jq -nc "$@"
}

now() {
    perl -MTime::HiRes=time -e 'printf "%.6f", time'
}

# await_server <path> <audit id>: reads the row until the server half of the audit stored its issues; leaves the
# row in $OUT
await_server() {
    local v deadline
    v=$(vars --arg path "$1" --arg lang "$LANGUAGE" '{path: $path, lang: $lang}')
    deadline=$((SECONDS + WAIT_LIMIT))
    while :; do
        gql "$ROW" "$v" >/dev/null
        jq -e --arg id "$2" '.data.contentGovernance.mainResource.audits[] | select(.origin == "SERVER" and .auditId == $id)' \
            "$OUT" >/dev/null && return
        if [ "$SECONDS" -ge "$deadline" ]; then
            echo "The server half of audit $2 of $1 did not end in ${WAIT_LIMIT}s" >&2
            exit 1
        fi
        sleep 0.1
    done
}

server_issues() {
    jq '[.data.contentGovernance.mainResource.issues[] | select(.origin == "SERVER")] | length' "$OUT"
}

# audit_every_row <label>: audits every row of the site view, one at a time until its server half ends, and reports
# the total wall time. It ends each foreign half with its groups failed, which keeps their stored issues.
audit_every_row() {
    local paths=() offset n path start audit elapsed issues=0
    for ((offset = 0; ; offset += PAGE)); do
        v=$(vars --arg site "$SITE" --arg lang "$LANGUAGE" --argjson offset "$offset" --argjson limit "$PAGE" \
            '{site: $site, lang: $lang, offset: $offset, limit: $limit}')
        gql "$ROW_PATHS" "$v" >/dev/null
        n=$(jq '.data.contentGovernance.mainResources.rows | length' "$OUT")
        while IFS= read -r path; do
            paths+=("$path")
        done < <(jq -r '.data.contentGovernance.mainResources.rows[].path' "$OUT")
        [ "$n" -lt "$PAGE" ] && break
    done
    start=$(now)
    for path in "${paths[@]}"; do
        v=$(vars --arg path "$path" --arg lang "$LANGUAGE" '{path: $path, lang: $lang}')
        gql "$PAGE_AUDIT" "$v" >/dev/null
        audit=$(jq -r '.data.contentGovernance.auditPage.auditId' "$OUT")
        failed=$(jq -c '[.data.contentGovernance.auditPage.foreignAudit.groups[].uuid]' "$OUT")
        if [ "$failed" != "[]" ]; then
            token=$(jq -r '.data.contentGovernance.auditPage.foreignAudit.token' "$OUT")
            v=$(vars --arg audit "$audit" --arg token "$token" --argjson failed "$failed" \
                '{audit: $audit, token: $token, failed: $failed}')
            gql "$CLOSE" "$v" >/dev/null
        fi
        await_server "$path" "$audit"
        issues=$((issues + $(server_issues)))
    done
    elapsed=$(awk -v a="$start" -v b="$(now)" 'BEGIN { printf "%.6f", b - a }')
    report "$1" "$elapsed" "${#paths[@]} rows, $issues server issues"
}

audit_every_row "auditPage on every row"

v=$(vars --arg q "SELECT * FROM [jnt:page] WHERE ISDESCENDANTNODE('/sites/$SITE')" '{q: $q}')
gql "$PAGES" "$v" >/dev/null
pages=$(jq -r '.data.jcr.nodesByQuery.nodes[].path' "$OUT")
for page in $pages; do
    v=$(vars --arg path "$page" --arg lang "$LANGUAGE" '{path: $path, lang: $lang}')
    t=$(gql "$ROW" "$v")
    report "mainResource ${page#/sites/"$SITE"}" "$t" "$(jq -r '.data.contentGovernance.mainResource.issues | length' "$OUT") issues"
done

# site_view <label> <variables as JSON>: times one page of the table of the site view
site_view() {
    t=$(gql "$SITE_VIEW" "$2")
    report "$1" "$t" "$(jq -r '.data.contentGovernance.mainResources | "\(.rows | length) of \(.total) rows, \(.auditedCount) of \(.mainResourceCount) audited"' "$OUT")"
}

v=$(vars --arg site "$SITE" --arg lang "$LANGUAGE" '{site: $site, lang: $lang}')
t=$(gql "$COUNTS_ONLY" "$v")
report "mainResources counts, no row" "$t" "$(jq -r '.data.contentGovernance.mainResources | "\([.counts[] | .major + .minor] | add // 0) issues"' "$OUT")"
domain=$(jq -r '.data.contentGovernance.mainResources.counts | max_by(.major) | .domain // ""' "$OUT")
total=$(jq -r '.data.contentGovernance.mainResources.total' "$OUT")
site_view "mainResources first $TABLE_PAGE rows" "$(vars --arg site "$SITE" --arg lang "$LANGUAGE" \
    --argjson limit "$TABLE_PAGE" '{site: $site, lang: $lang, limit: $limit}')"
site_view "mainResources last $TABLE_PAGE rows" "$(vars --arg site "$SITE" --arg lang "$LANGUAGE" \
    --argjson limit "$TABLE_PAGE" --argjson offset "$((total - total % TABLE_PAGE))" \
    '{site: $site, lang: $lang, offset: $offset, limit: $limit}')"
site_view "mainResources first $TABLE_PAGE rows of $domain" "$(vars --arg site "$SITE" --arg lang "$LANGUAGE" \
    --arg domain "$domain" --argjson limit "$TABLE_PAGE" '{site: $site, lang: $lang, domain: $domain, limit: $limit}')"
site_view "mainResources first $TABLE_PAGE rows with p00" "$(vars --arg site "$SITE" --arg lang "$LANGUAGE" \
    --argjson limit "$TABLE_PAGE" '{site: $site, lang: $lang, path: "P00", limit: $limit}')"

audit_every_row "auditPage on every row again"

v=$(vars --arg site "$SITE" --arg lang "$LANGUAGE" '{site: $site, lang: $lang}')
t=$(gql "$SITE_AUDIT" "$v")
report "auditSite" "$t" "$(jq -r '.data.contentGovernance.auditSite | "\(.issues | length) site issues, \(.failedGroupUuids | length) failed groups"' "$OUT")"

home="/sites/$SITE/home"
v=$(vars --arg path "$home" --arg lang "$LANGUAGE" '{path: $path, lang: $lang}')
t=$(gql "$PAGE_AUDIT" "$v")
report "auditPage /home, until it returns" "$t" ""
ran=$(jq -c '[.data.contentGovernance.auditPage.foreignAudit.groups[].uuid]' "$OUT")
audit=$(jq -r '.data.contentGovernance.auditPage.foreignAudit.id' "$OUT")
token=$(jq -r '.data.contentGovernance.auditPage.foreignAudit.token' "$OUT")
page=$(jq -r '.data.contentGovernance.auditPage.foreignAudit.mainResourceUuid' "$OUT")
axe=$(jq -r '.data.contentGovernance.auditPage.foreignAudit.groups[] | select(.nodeType == "contentgovernance:wcagA") | .uuid' "$OUT")
weight=$(jq -r '.data.contentGovernance.auditPage.foreignAudit.groups[] | select(.nodeType == "contentgovernance:ecodesign") | .uuid' "$OUT")

issues=$(vars --arg axe "$axe" --arg weight "$weight" --arg page "$page" '[
    (range(1; 4) as $i | {groupUuid: $axe, checkId: "imageAlt", nodeUuid: $page,
      locator: [{key: "selector", value: "main > img:nth-of-type(\($i))"}],
      data: [{key: "html", value: "<img src=\"/files/hero.jpg\">"}]}),
    {groupUuid: $weight, checkId: "pageWeight", nodeUuid: $page,
     data: [{key: "totalBytes", value: "2516582"}, {key: "requests", value: "48"}]}]')
start=$(now)
await_server "$home" "$audit"
report "server half of /home" "$(awk -v a="$start" -v b="$(now)" 'BEGIN { printf "%.6f", b - a }')" "$(server_issues) server issues"

v=$(vars --arg audit "$audit" --arg token "$token" --argjson issues "$issues" --argjson ran "$ran" \
    '{audit: $audit, token: $token, issues: $issues, ran: $ran}')
t=$(gql "$SUBMIT" "$v")
report "submitForeignIssues" "$t" "$(jq -r '.data.contentGovernance.submitForeignIssues | length' "$OUT") foreign issues"

v=$(vars --arg path "$home" --arg lang "$LANGUAGE" '{path: $path, lang: $lang}')
t=$(gql "$ROW" "$v")
report "mainResource /home" "$t" "$(jq -r '.data.contentGovernance.mainResource.issues | group_by(.origin) | map("\(.[0].origin) \(length)") | join(", ")' "$OUT")"
