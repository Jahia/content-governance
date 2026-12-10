import { graphql } from "gql.tada";
import { IssueFields, RuleFields, StampFields } from "../issues/issues.gql.ts";

export const IS_MAIN_RESOURCE_QUERY = graphql(`
  query ContentGovernanceIsMainResource($path: String!) {
    jcr {
      nodeByPath(path: $path) {
        uuid
        workspace
        isNodeType(type: { types: ["jnt:page", "jmix:mainResource"] })
      }
    }
  }
`);

export const MAIN_RESOURCE_QUERY = graphql(
  `
    query ContentGovernanceMainResource(
      $siteKey: String!
      $path: String!
      $language: String!
      $interfaceLanguage: String
    ) {
      contentGovernance {
        rules(siteKey: $siteKey) {
          ...RuleFields
        }
        mainResource(path: $path, language: $language) {
          uuid
          path
          ...StampFields
          issues {
            ...IssueFields
            data {
              key
              value
            }
          }
        }
      }
    }
  `,
  [IssueFields, RuleFields, StampFields],
);

export const RUNNING_QUERY = graphql(
  `
    query ContentGovernanceRunning($path: String!, $language: String!) {
      contentGovernance {
        mainResource(path: $path, language: $language) {
          ...StampFields
        }
      }
    }
  `,
  [StampFields],
);

export const PROGRESS_QUERY = graphql(`
  query ContentGovernanceAuditProgress($path: String!, $language: String!) {
    contentGovernance {
      mainResource(path: $path, language: $language) {
        audits {
          origin
          auditId
        }
        running {
          origin
          auditId
        }
      }
    }
  }
`);

export const AUDIT_PAGE_MUTATION = graphql(`
  mutation ContentGovernanceAuditPage($path: String!, $language: String!) {
    contentGovernance {
      auditPage(path: $path, language: $language) {
        auditId
        foreignAudit {
          token
          mainResourceUuid
          rules {
            uuid
            nodeType
            checks {
              id
            }
            properties {
              key
              value
            }
          }
        }
      }
    }
  }
`);

export const SUBMIT_FOREIGN_ISSUES_MUTATION = graphql(`
  mutation ContentGovernanceSubmitForeignIssues(
    $auditId: String!
    $token: String!
    $issues: [InputContentGovernanceIssueInput]!
    $ranRuleUuids: [String]!
    $failedRuleUuids: [String]
  ) {
    contentGovernance {
      submitForeignIssues(
        auditId: $auditId
        token: $token
        issues: $issues
        ranRuleUuids: $ranRuleUuids
        failedRuleUuids: $failedRuleUuids
      ) {
        ruleUuid
      }
    }
  }
`);
