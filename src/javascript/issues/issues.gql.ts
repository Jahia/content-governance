import { graphql } from "gql.tada";

export const IssueFields = graphql(`
  fragment IssueFields on ContentGovernanceIssue {
    ruleUuid
    checkId
    severity
    ruleFailed
    message(interfaceLanguage: $interfaceLanguage)
  }
`);

export const SITE_QUERY = graphql(
  `
    query ContentGovernanceSite($siteKey: String!, $language: String!, $interfaceLanguage: String) {
      contentGovernance {
        rules(siteKey: $siteKey) {
          uuid
        }
        site(siteKey: $siteKey, language: $language) {
          path
          issues {
            ...IssueFields
          }
        }
      }
    }
  `,
  [IssueFields],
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
          path
          issues {
            ...IssueFields
          }
        }
      }
    }
  `,
  [IssueFields],
);

export const RULE_LABELS_QUERY = graphql(`
  query ContentGovernanceRuleLabels($uuids: [String!]!, $interfaceLanguage: String!) {
    jcr {
      nodesById(uuids: $uuids) {
        uuid
        workspace
        name
        label: property(name: "label", language: $interfaceLanguage) {
          value
        }
        english: property(name: "label", language: "en") {
          value
        }
      }
    }
  }
`);
