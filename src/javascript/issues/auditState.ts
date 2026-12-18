import { graphql } from "gql.tada";

export type AuditState = ReturnType<typeof graphql.scalar<"ContentGovernanceState">>;
