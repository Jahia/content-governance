import { graphql, parse, type TadaDocumentNode } from "gql.tada";
import {
  IssueFields,
  CheckGroupFields,
  NodeLabelFields,
  StampFields,
} from "../issues/issues.gql.ts";

export const IS_MAIN_RESOURCE_QUERY = graphql(`
  query ContentGovernanceIsMainResource($path: String!) {
    jcr {
      nodeByPath(path: $path) {
        uuid
        workspace
        isNodeType(type: { types: ["jnt:page", "jmix:mainResource"] })
        site {
          uuid
          workspace
          installedModulesWithAllDependencies
        }
      }
    }
  }
`);

export type NodesByPath = { jcr: Record<string, { uuid: string } | null> | null };

/** One `nodeByPath` for each path: `n0` reads `$p0`, `n1` reads `$p1`, and so on. */
export function nodesByPathQuery(
  count: number,
): TadaDocumentNode<NodesByPath, Record<string, string>> {
  const indexes = [...Array(count).keys()];
  return parse(`
    query ContentGovernanceNodesByPath(${indexes.map((index) => `$p${index}: String!`).join(", ")}) {
      jcr {
        ${indexes.map((index) => `n${index}: nodeByPath(path: $p${index}) { uuid }`).join("\n")}
      }
    }
  `);
}

export const MAIN_RESOURCE_QUERY = graphql(
  `
    query ContentGovernanceMainResource(
      $siteKey: String!
      $path: String!
      $language: String!
      $interfaceLanguage: String!
    ) {
      contentGovernance {
        groups(siteKey: $siteKey, scope: MAIN_RESOURCE) {
          ...CheckGroupFields
        }
        mainResource(path: $path, language: $language) {
          uuid
          path
          node {
            ...NodeLabelFields
          }
          state
          ...StampFields
          counts {
            domain
            major
            minor
          }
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
  [IssueFields, CheckGroupFields, StampFields, NodeLabelFields],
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

export const AUDIT_STATE_QUERY = graphql(`
  query ContentGovernanceAuditState($path: String!, $language: String!, $auditId: String!) {
    contentGovernance {
      mainResource(path: $path, language: $language) {
        auditState(auditId: $auditId)
        audits {
          auditId
          failedGroupUuids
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
          groups {
            uuid
            nodeType
            checks {
              id
              threshold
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
    $ranGroupUuids: [String]!
    $failedGroupUuids: [String]
  ) {
    contentGovernance {
      submitForeignIssues(
        auditId: $auditId
        token: $token
        issues: $issues
        ranGroupUuids: $ranGroupUuids
        failedGroupUuids: $failedGroupUuids
      ) {
        groupUuid
      }
    }
  }
`);
