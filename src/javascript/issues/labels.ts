import type { ApolloClient, NormalizedCacheObject } from "@apollo/client";
import { i18n, NAMESPACE } from "../i18n.ts";
import { CHECK_LABELS_QUERY, NODES_QUERY, RULE_LABELS_QUERY } from "./issues.gql.ts";
import { present, type Rule } from "./model.ts";

export type Client = ApolloClient<NormalizedCacheObject>;

export type RuleLabel = { label: string; advice?: string; lastModified?: string };

export type NodeLabel = {
  path: string;
  name: string;
  type: string;
  properties: ReadonlyMap<string, string>;
};

export type Labels = {
  rules: ReadonlyMap<string, RuleLabel>;
  /** By `<rule uuid>/<check id>`: the label that the inspector gives the check of a rule. */
  ruleChecks: ReadonlyMap<string, string>;
  /** By `<rule node type>/<check id>`; a check is a property of its rule node type. */
  checks: ReadonlyMap<string, string>;
  ruleTypes: ReadonlyMap<string, string>;
  nodes: ReadonlyMap<string, NodeLabel>;
  ruleTypeOf: ReadonlyMap<string, string>;
};

export const NO_LABELS: Labels = {
  rules: new Map(),
  ruleChecks: new Map(),
  checks: new Map(),
  ruleTypes: new Map(),
  nodes: new Map(),
  ruleTypeOf: new Map(),
};

/** A readable form of an id with no label yet: `tooShort` and `image-alt` read "Too short", "Image alt". */
export function humanize(id: string): string {
  const words = id
    .replace(/^[^:]*:/, "")
    .replace(/([a-z0-9])([A-Z])/g, "$1 $2")
    .replace(/[-_.]+/g, " ")
    .trim()
    .toLowerCase();
  return words.charAt(0).toUpperCase() + words.slice(1);
}

export function checkLabel(labels: Labels, ruleUuid: string, checkId: string): string {
  const ruleType = labels.ruleTypeOf.get(ruleUuid);
  return (
    labels.ruleChecks.get(`${ruleUuid}/${checkId}`) ??
    (ruleType && labels.checks.get(`${ruleType}/${checkId}`)) ??
    humanize(checkId)
  );
}

export function ruleLabel(labels: Labels, ruleUuid: string): string {
  const ruleType = labels.ruleTypeOf.get(ruleUuid);
  return (
    labels.rules.get(ruleUuid)?.label ??
    (ruleType ? (labels.ruleTypes.get(ruleType) ?? humanize(ruleType)) : ruleUuid)
  );
}

/** The folders of the domain of a rule, then its title: "Accessibility › Forms › Labels of fields". */
export function ruleTrail(labels: Labels, rules: readonly Rule[], ruleUuid: string): string {
  const levels = rules.find((rule) => rule.uuid === ruleUuid)?.domain?.levels ?? [];
  return [...levels.map((level) => level.title), ruleLabel(labels, ruleUuid)].join(" › ");
}

async function safely<T>(read: () => Promise<T>, fallback: T): Promise<T> {
  try {
    return await read();
  } catch {
    return fallback;
  }
}

async function loadRuleLabels(client: Client, uuids: string[], interfaceLanguage: string) {
  if (uuids.length === 0) {
    return new Map<string, RuleLabel>();
  }
  const { data } = await client.query({
    query: RULE_LABELS_QUERY,
    variables: { uuids, interfaceLanguage },
    fetchPolicy: "network-only",
  });
  return new Map(
    present(data.jcr.nodesById).map((node): [string, RuleLabel] => [
      node.uuid,
      {
        label: node.title?.value ?? node.english?.value ?? humanize(node.name),
        advice: node.advice?.value ?? node.englishAdvice?.value ?? undefined,
        lastModified: node.lastModified?.value ?? undefined,
      },
    ]),
  );
}

async function loadCheckLabels(client: Client, interfaceLanguage: string) {
  const { data } = await client.query({
    query: CHECK_LABELS_QUERY,
    variables: { interfaceLanguage },
  });
  const checks = new Map<string, string>();
  const ruleTypes = new Map<string, string>();
  for (const type of present(data.jcr.nodeTypes?.nodes ?? [])) {
    if (!type.name) {
      continue;
    }
    const local = type.name.replace(/^[^:]*:/, "");
    if (type.displayName && type.displayName !== local) {
      ruleTypes.set(type.name, type.displayName);
    }
    for (const property of present(type.properties ?? [])) {
      if (property.name && isLabel(property.name, property.displayName)) {
        checks.set(`${type.name}/${property.name}`, property.displayName);
      }
    }
  }
  return { checks, ruleTypes };
}

/** Jahia shows the name, or the name with `_` for `:`, when no resource bundle labels a property. */
const isLabel = (name: string, label: string | null | undefined): label is string =>
  Boolean(label) && label !== name && label !== name.replace(":", "_");

export function propertyLabel(labels: Labels, nodeUuid: string | null, property: string): string {
  return (nodeUuid && labels.nodes.get(nodeUuid)?.properties.get(property)) ?? humanize(property);
}

export async function loadNodeLabels(
  client: Client,
  uuids: readonly string[],
  properties: readonly string[],
  language: string,
  interfaceLanguage: string,
): Promise<Map<string, NodeLabel>> {
  const unique = [...new Set(uuids)];
  if (unique.length === 0) {
    return new Map();
  }
  // nodesById fails as a whole when one node is gone, so a missing label falls back to the path.
  return safely(async () => {
    const { data } = await client.query({
      query: NODES_QUERY,
      variables: {
        uuids: unique,
        properties: [...new Set(properties)],
        language,
        interfaceLanguage,
      },
      fetchPolicy: "network-only",
    });
    return new Map(
      present(data.jcr.nodesById).map((node): [string, NodeLabel] => [
        node.uuid,
        {
          path: node.path,
          name: shorten(node.displayName ?? node.path),
          type: node.primaryNodeType.displayName ?? node.primaryNodeType.name ?? "",
          properties: new Map(
            present(node.properties ?? []).flatMap((property): [string, string][] => {
              const label = property.definition?.displayName;
              if (isLabel(property.name, label)) {
                return [[property.name, label]];
              }
              const own = i18n.t(`properties.${property.name.replace(":", "_")}`, {
                ns: NAMESPACE,
                lng: interfaceLanguage,
                defaultValue: "",
              });
              return own ? [[property.name, own]] : [];
            }),
          ),
        },
      ]),
    );
  }, new Map());
}

export async function loadLabels(
  client: Client,
  rules: readonly Rule[],
  targets: readonly { nodeUuid: string | null; property: string | null }[],
  language: string,
  interfaceLanguage: string,
): Promise<Labels> {
  const [ruleLabels, checkLabels, nodes] = await Promise.all([
    safely(
      () =>
        loadRuleLabels(
          client,
          rules.map((rule) => rule.uuid),
          interfaceLanguage,
        ),
      new Map<string, RuleLabel>(),
    ),
    safely(() => loadCheckLabels(client, interfaceLanguage), {
      checks: new Map<string, string>(),
      ruleTypes: new Map<string, string>(),
    }),
    loadNodeLabels(
      client,
      present(targets.map((target) => target.nodeUuid)),
      present(targets.map((target) => target.property)),
      language,
      interfaceLanguage,
    ),
  ]);
  return {
    rules: ruleLabels,
    ruleChecks: new Map(
      rules.flatMap((rule) =>
        rule.checks.flatMap((check) =>
          check.label ? [[`${rule.uuid}/${check.id}`, check.label] as const] : [],
        ),
      ),
    ),
    ...checkLabels,
    nodes,
    ruleTypeOf: new Map(rules.map((rule) => [rule.uuid, rule.nodeType])),
  };
}

/** A rich text is labelled by its whole text: keep the first words. */
export function shorten(text: string, max = 60): string {
  const flat = text.replace(/\s+/g, " ").trim();
  return flat.length <= max
    ? flat
    : `${flat.slice(0, flat.lastIndexOf(" ", max) > 0 ? flat.lastIndexOf(" ", max) : max)}…`;
}
