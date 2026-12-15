import { graphql } from "gql.tada";

export const IssueFields = graphql(`
  fragment IssueFields on ContentGovernanceIssue {
    groupUuid
    checkId
    severity
    groupFailed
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

export const CheckGroupFields = graphql(`
  fragment CheckGroupFields on ContentGovernanceCheckGroup {
    uuid
    nodeType
    scope
    title(interfaceLanguage: $interfaceLanguage)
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
        groups(siteKey: $siteKey) {
          ...CheckGroupFields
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
  [IssueFields, CheckGroupFields, StampFields],
);

export const MAIN_RESOURCES_QUERY = graphql(
  `
    query ContentGovernanceMainResources(
      $siteKey: String!
      $language: String!
      $pathContains: String
      $offset: Int
      $limit: Int
    ) {
      contentGovernance {
        mainResources(
          siteKey: $siteKey
          language: $language
          pathContains: $pathContains
          offset: $offset
          limit: $limit
        ) {
          total
          mainResourceCount
          auditedCount
          counts {
            domain
            major
            minor
          }
          rows {
            uuid
            path
            state
            ...StampFields
            counts {
              domain
              major
              minor
            }
          }
        }
      }
    }
  `,
  [StampFields],
);

export const AUDIT_SITE_MUTATION = graphql(`
  mutation ContentGovernanceAuditSite($siteKey: String!, $language: String!) {
    contentGovernance {
      auditSite(siteKey: $siteKey, language: $language) {
        auditId
        failedGroupUuids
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
          icon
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
