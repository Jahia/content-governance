#!/bin/bash
# The CI copies the jars of the build job into artifacts/ before this script runs; a local run takes the
# jars that `mvn clean install` left in the target folder of each module. @jahia/cypress then builds the
# tests image.
mkdir -p ./artifacts
for file in ../content-governance/target/*-SNAPSHOT.jar ../extensions/*/target/*-SNAPSHOT.jar; do
  if [[ -e "$file" && "$file" != *-sources.jar ]]; then
    cp "$file" ./artifacts/
  fi
done

# The audit spec checks the axe-core version the module declares (cypress/plugins/index.ts)
cp ../content-governance/package.json ./module-package.json

version=$(node -p "require('./package.json').devDependencies['@jahia/cypress']")
echo Using @jahia/cypress@$version...
npx --yes --package @jahia/cypress@$version ci.build
