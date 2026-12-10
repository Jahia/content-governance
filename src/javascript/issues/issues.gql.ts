import { graphql } from "gql.tada";

export const IssueFields = graphql(`
  fragment IssueFields on ContentGovernanceIssue {
    ruleUuid
    checkId
    severity
    ruleFailed
    message(interfaceLanguage: $interfaceLanguage)
    target {
      nodeUuid
      property
      locator {
        key
        value
      }
    }
  }
`);

export const StampFields = graphql(`
  fragment StampFields on ContentGovernanceMainResource {
    audits {
      origin
      auditId
      user
      timestamp
    }
    running {
      origin
      auditId
      user
      startedAt
    }
  }
`);

export const RuleFields = graphql(`
  fragment RuleFields on ContentGovernanceRule {
    uuid
    nodeType
    scope
    checks {
      id
      severity
      label(interfaceLanguage: $interfaceLanguage)
    }
    domain {
      path
      levels {
        name
        path
        rank
        title(interfaceLanguage: $interfaceLanguage)
      }
    }
  }
`);

export const SITE_QUERY = graphql(
  `
    query ContentGovernanceSite(
      $siteKey: String!
      $sitePath: String!
      $language: String!
      $interfaceLanguage: String
    ) {
      jcr {
        nodeByPath(path: $sitePath) {
          uuid
          workspace
          displayName(language: $language)
        }
      }
      contentGovernance {
        rules(siteKey: $siteKey) {
          ...RuleFields
        }
        site(siteKey: $siteKey, language: $language) {
          uuid
          path
          ...StampFields
          issues {
            ...IssueFields
          }
        }
      }
    }
  `,
  [IssueFields, RuleFields, StampFields],
);

export const ROWS_QUERY = graphql(
  `
    query ContentGovernanceRows(
      $siteKey: String!
      $language: String!
      $interfaceLanguage: String
      $offset: Int
      $limit: Int
    ) {
      contentGovernance {
        mainResources(siteKey: $siteKey, language: $language, offset: $offset, limit: $limit) {
          uuid
          path
          ...StampFields
          issues {
            ...IssueFields
          }
        }
      }
    }
  `,
  [IssueFields, StampFields],
);

export const AUDIT_SITE_MUTATION = graphql(`
  mutation ContentGovernanceAuditSite($siteKey: String!, $language: String!) {
    contentGovernance {
      auditSite(siteKey: $siteKey, language: $language) {
        auditId
        failedRuleUuids
      }
    }
  }
`);

export const RULE_LABELS_QUERY = graphql(`
  query ContentGovernanceRuleLabels($uuids: [String!]!, $interfaceLanguage: String!) {
    jcr {
      nodesById(uuids: $uuids) {
        uuid
        workspace
        name
        title: property(name: "jcr:title", language: $interfaceLanguage) {
          value
        }
        english: property(name: "jcr:title", language: "en") {
          value
        }
        advice: property(name: "advice", language: $interfaceLanguage) {
          value
        }
        englishAdvice: property(name: "advice", language: "en") {
          value
        }
        lastModified: property(name: "jcr:lastModified") {
          value
        }
      }
    }
  }
`);

export const CHECK_LABELS_QUERY = graphql(`
  query ContentGovernanceCheckLabels($interfaceLanguage: String!) {
    jcr {
      nodeTypes(filter: { includeTypes: ["contentgovernance:rule"], includeMixins: false }) {
        nodes {
          name
          displayName(language: $interfaceLanguage)
          properties {
            name
            displayName(language: $interfaceLanguage)
          }
        }
      }
    }
  }
`);

export const NODES_QUERY = graphql(`
  query ContentGovernanceNodes(
    $uuids: [String!]!
    $properties: [String]
    $language: String!
    $interfaceLanguage: String!
  ) {
    jcr {
      nodesById(uuids: $uuids) {
        uuid
        workspace
        path
        displayName(language: $language)
        primaryNodeType {
          name
          displayName(language: $interfaceLanguage)
        }
        properties(names: $properties, language: $language) {
          name
          definition {
            displayName(language: $interfaceLanguage)
          }
        }
      }
    }
  }
`);

export const LAST_CHANGES_QUERY = graphql(`
  query ContentGovernanceLastChanges($uuids: [String!]!, $language: String!) {
    jcr {
      nodesById(uuids: $uuids) {
        uuid
        workspace
        aggregatedLastModifiedDate(
          language: $language
          recursionTypesFilter: { multi: NONE, types: ["jnt:page", "jmix:mainResource"] }
        )
      }
    }
  }
`);
