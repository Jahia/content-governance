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
    title(interfaceLanguage: $interfaceLanguage)
    advice(interfaceLanguage: $interfaceLanguage)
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

export const STATE_QUERY = graphql(`
  query ContentGovernanceState($path: String!, $language: String!) {
    contentGovernance {
      mainResource(path: $path, language: $language) {
        uuid
        state
      }
    }
  }
`);
