#!/bin/bash
# Runs the Cypress suite against a running Jahia, set up as the nightly sets up its own: the modules of
# provisioning-manifest-build.yml, then the jars that `mvn clean install` left at the root (the module and
# its extensions) and the test module (jahia-module/), which this script builds. Run `mvn clean install` at
# the root first. Arguments go to `cypress run`:
#
#   ./local.run.sh                                   # the whole suite, about 15 minutes
#   ./local.run.sh --spec cypress/e2e/audit.spec.ts  # one spec
#   SKIP_DEPLOY=1 ./local.run.sh --spec ...          # the specs only, on modules already deployed
#
# JAHIA_URL and SUPER_USER_PASSWORD come from .env, else from .env.example (http://localhost:8080, root1234).
# The Jahia must be 8.2.3 or later with a license (jahia/jahia-ee:8.2.3.2 is the image of the nightly).
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=set-env.sh
source ./set-env.sh
JAHIA_URL=${JAHIA_URL:-http://localhost:8080}
SUPER_USER_PASSWORD=${SUPER_USER_PASSWORD:-root1234}
export JAHIA_URL SUPER_USER_PASSWORD
export CYPRESS_CG_TEMPLATE_SET=${CYPRESS_CG_TEMPLATE_SET:-classic-templates}

provision() {
  curl --fail-with-body --silent --show-error -u "root:${SUPER_USER_PASSWORD}" \
    "${JAHIA_URL}/modules/api/provisioning" "$@"
  echo
}

if [[ "${SKIP_DEPLOY:-}" != "1" ]]; then
  jars=(../content-governance/target/content-governance-*-SNAPSHOT.jar ../extensions/*/target/*-SNAPSHOT.jar)
  for jar in "${jars[@]}"; do
    [[ -e "$jar" ]] || { echo "No jar at $jar: run mvn clean install at the root first" >&2; exit 1; }
  done

  echo "Building the test module..."
  mvn -B -q -f jahia-module/pom.xml clean install -DskipTests
  jars+=(jahia-module/target/content-governance-test-module-*-SNAPSHOT.jar)

  echo "Provisioning ${JAHIA_URL} (provisioning-manifest-build.yml)..."
  provision -F "script=@provisioning-manifest-build.yml;type=text/yaml"

  script='['
  files=()
  for jar in "${jars[@]}"; do
    script+="{\"installOrUpgradeBundle\":\"$(basename "$jar")\",\"autoStart\":true,\"uninstallPreviousVersion\":true},"
    files+=(-F "file=@${jar}")
  done
  script="${script%,}]"
  echo "Deploying $(printf '%s ' "${jars[@]##*/}")..."
  provision -F "script=${script};type=application/json" "${files[@]}"
fi

yarn install --frozen-lockfile --silent
npx cypress run --browser electron "$@"
