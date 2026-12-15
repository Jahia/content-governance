#!/usr/bin/env bash
# The development Jahia of content-governance 2.
#
#   dev/jahia.sh init <license.xml>   writes .env: the license, base64-encoded, and the root password
#   dev/jahia.sh up                   starts Jahia and MariaDB, and waits until Jahia answers
#   dev/jahia.sh provision            installs app-shell 4 and jContent 3.8.2, imports Digitall and Luxe, installs
#                                     the module that mvn install built and enables it on Digitall and Luxe (once)
#   dev/jahia.sh deploy               installs the module that mvn install built, and seeds the groups of checks
#   dev/jahia.sh down                 stops the containers and keeps the data
#   dev/jahia.sh reset                removes the containers and their data
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CACHE="$ROOT/.cache"
LUXE_JAR_URL='https://devtools.jahia.com/nexus/content/groups/public/org/jahia/modules/luxe-prepackaged-website/1.1.0/luxe-prepackaged-website-1.1.0.jar'
JAHIA_URL="${JAHIA_URL:-http://localhost:8080}"

compose() { docker compose --project-directory "$ROOT" "$@"; }

module_jar() {
    local jar
    jar="$(ls "$ROOT"/target/content-governance-*.jar 2>/dev/null | grep -v -- '-sources\.jar$' | head -1)"
    [ -n "$jar" ] || { echo "No module in target/: mvn install first" >&2; exit 1; }
    printf '%s' "$jar"
}

password() {
    # shellcheck disable=SC1091
    (set -a; . "$ROOT/.env"; printf '%s' "$SUPER_USER_PASSWORD")
}

wait_for_jahia() {
    echo "Waiting for Jahia at $JAHIA_URL ..."
    for _ in $(seq 1 120); do
        # /start answers 401 to an anonymous request: the login page tells that Jahia serves.
        if curl -fs -o /dev/null "$JAHIA_URL/cms/login"; then
            echo "Jahia answers."
            return 0
        fi
        sleep 5
    done
    echo "Jahia did not answer in 10 minutes: docker compose logs jahia" >&2
    return 1
}

case "${1:-}" in
    init)
        license="${2:?usage: dev/jahia.sh init <license.xml>}"
        [ -f "$license" ] || { echo "No file $license" >&2; exit 1; }
        {
            echo "SUPER_USER_PASSWORD=root1234"
            printf 'JAHIA_LICENSE=%s\n' "$(base64 < "$license" | tr -d '\n')"
        } > "$ROOT/.env"
        chmod 600 "$ROOT/.env"
        echo "Wrote .env (license and root password)."
        ;;
    up)
        compose up -d
        wait_for_jahia
        ;;
    provision)
        jar="$(module_jar)"
        mkdir -p "$CACHE"
        if [ ! -f "$CACHE/luxe.zip" ]; then
            echo "Downloading the export of Luxe ..."
            curl -fsSL -o "$CACHE/luxe-prepackaged-website.jar" "$LUXE_JAR_URL"
            unzip -o -q "$CACHE/luxe-prepackaged-website.jar" 'META-INF/prepackagedSites/luxe.zip' -d "$CACHE"
            unzip -o -q "$CACHE/META-INF/prepackagedSites/luxe.zip" luxe.zip -d "$CACHE"
        fi
        wait_for_jahia
        echo "Provisioning app-shell, jContent, Digitall, Luxe and $(basename "$jar"): a few minutes ..."
        password | curl -fsS --max-time 1800 -u "root:$(cat)" \
            -F "script=@$ROOT/dev/provisioning.yml;type=text/yaml" \
            -F "file=@$CACHE/luxe.zip" \
            -F "file=@$jar;filename=content-governance.jar" \
            -F "file=@$ROOT/dev/enable-on-sites.groovy" \
            "$JAHIA_URL/modules/api/provisioning"
        echo
        echo "Provisioned."
        ;;
    deploy)
        jar="$(module_jar)"
        wait_for_jahia
        echo "Deploying $(basename "$jar") ..."
        password | curl -fsS --max-time 600 -u "root:$(cat)" \
            -F "script=@$ROOT/dev/deploy.yml;type=text/yaml" \
            -F "file=@$jar;filename=content-governance.jar" \
            "$JAHIA_URL/modules/api/provisioning"
        echo
        JAHIA_PASSWORD="$(password)" "$ROOT/dev/seed-rules.sh" "$JAHIA_URL"
        echo "Deployed."
        ;;
    down)
        compose stop
        ;;
    reset)
        compose down -v
        ;;
    *)
        sed -n '2,10p' "$0"
        exit 1
        ;;
esac
