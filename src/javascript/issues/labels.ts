import type { ApolloClient } from "@apollo/client";
import { i18n, NAMESPACE } from "../i18n.ts";
import { NODES_QUERY } from "./issues.gql.ts";
import { present, type CheckGroup } from "./model.ts";

export type Client = ApolloClient<object>;

export type GroupLabel = { label: string };

export type NodeLabel = {
  path: string;
  name: string;
  type: string;
  /** The URL of the icon of the primary type. */
  icon: string | undefined;
  properties: ReadonlyMap<string, string>;
};

export type Labels = {
  groups: ReadonlyMap<string, GroupLabel>;
  /** By `<group uuid>/<check id>`. */
  groupChecks: ReadonlyMap<string, string>;
  nodes: ReadonlyMap<string, NodeLabel>;
};

export const NO_LABELS: Labels = {
  groups: new Map(),
  groupChecks: new Map(),
  nodes: new Map(),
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

export const checkLabel = (labels: Labels, groupUuid: string, checkId: string): string =>
  labels.groupChecks.get(`${groupUuid}/${checkId}`) ?? humanize(checkId);

export const groupLabel = (labels: Labels, groupUuid: string): string =>
  labels.groups.get(groupUuid)?.label ?? groupUuid;

export type Trail = { domains: string[]; group: string };

export function groupTrail(
  labels: Labels,
  groups: readonly CheckGroup[],
  groupUuid: string,
): Trail {
  const levels = groups.find((group) => group.uuid === groupUuid)?.domain?.levels ?? [];
  return { domains: levels.map((level) => level.title), group: groupLabel(labels, groupUuid) };
}

async function safely<T>(read: () => Promise<T>, fallback: T): Promise<T> {
  try {
    return await read();
  } catch {
    return fallback;
  }
}

/** Jahia shows the name, or the name with `_` for `:`, when no resource bundle labels a property. */
const isLabel = (name: string, label: string | null | undefined): label is string =>
  Boolean(label) && label !== name && label !== name.replace(":", "_");

/** The API gives the icon of a type with the context path already, and without its extension. */
export const iconUrl = (icon: string | null | undefined): string | undefined =>
  icon ? (icon.endsWith(".png") ? icon : `${icon}.png`) : undefined;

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
          icon: iconUrl(node.primaryNodeType.icon),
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
  groups: readonly CheckGroup[],
  targets: readonly { nodeUuid: string | null; property: string | null }[],
  language: string,
  interfaceLanguage: string,
): Promise<Labels> {
  const nodes = await loadNodeLabels(
    client,
    present(targets.map((target) => target.nodeUuid)),
    present(targets.map((target) => target.property)),
    language,
    interfaceLanguage,
  );
  return {
    groups: new Map(
      groups.map((group): [string, GroupLabel] => [group.uuid, { label: group.title }]),
    ),
    groupChecks: new Map(
      groups.flatMap((group) =>
        group.checks.flatMap((check) =>
          check.label ? [[`${group.uuid}/${check.id}`, check.label] as const] : [],
        ),
      ),
    ),
    nodes,
  };
}

/** A rich text is labelled by its whole text: keep the first words. */
export function shorten(text: string, max = 60): string {
  const flat = text.replace(/\s+/g, " ").trim();
  return flat.length <= max
    ? flat
    : `${flat.slice(0, flat.lastIndexOf(" ", max) > 0 ? flat.lastIndexOf(" ", max) : max)}…`;
}
