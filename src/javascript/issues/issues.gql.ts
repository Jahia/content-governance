import { graphql } from "gql.tada";

export const NodeLabelFields = graphql(`
  fragment NodeLabelFields on JCRNode {
    uuid
    workspace
    path
    displayName(language: $language)
    primaryNodeType {
      name
      displayName(language: $interfaceLanguage)
      icon
    }
  }
`);

export const IssueFields = graphql(
  `
    fragment IssueFields on ContentGovernanceIssue {
      groupUuid
      checkId
      severity
      groupFailed
      message(interfaceLanguage: $interfaceLanguage)
      target {
        nodeUuid
        node {
          ...NodeLabelFields
        }
        property
        language
        propertyDefinition {
          displayName(language: $interfaceLanguage)
        }
        locator {
          key
          value
        }
      }
    }
  `,
  [NodeLabelFields],
);

export const StampFields = graphql(`
  fragment StampFields on ContentGovernanceMainResource {
    lastAudit {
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
    title(interfaceLanguage: $interfaceLanguage)
    checks {
      id
      label(interfaceLanguage: $interfaceLanguage)
    }
    domain {
      name
      rank
      title(interfaceLanguage: $interfaceLanguage)
    }
  }
`);

export const SITE_QUERY = graphql(
  `
    query ContentGovernanceSite(
      $siteKey: String!
      $sitePath: String!
      $scope: ContentGovernanceScope!
      $language: String!
      $interfaceLanguage: String!
    ) {
      jcr {
        nodeByPath(path: $sitePath) {
          uuid
          workspace
          displayName(language: $language)
        }
      }
      contentGovernance {
        groups(siteKey: $siteKey, scope: $scope) {
          ...CheckGroupFields
        }
        groupRoots(siteKey: $siteKey, scope: $scope) {
          siteKey
          path
          node {
            uuid
            workspace
          }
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
      $orderBy: ContentGovernanceMainResourceOrder
      $ascending: Boolean
      $domain: String
      $offset: Int
      $limit: Int
    ) {
      contentGovernance {
        mainResources(
          siteKey: $siteKey
          language: $language
          pathContains: $pathContains
          orderBy: $orderBy
          ascending: $ascending
          domain: $domain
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
            node {
              uuid
              workspace
              displayName(language: $language)
            }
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

export const MAIN_RESOURCE_STATES_QUERY = graphql(`
  query ContentGovernanceMainResourceStates(
    $siteKey: String!
    $language: String!
    $offset: Int
    $limit: Int
    $withState: Boolean!
  ) {
    contentGovernance {
      mainResources(siteKey: $siteKey, language: $language, offset: $offset, limit: $limit) {
        total
        rows {
          uuid
          path
          state @include(if: $withState)
        }
      }
    }
  }
`);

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
