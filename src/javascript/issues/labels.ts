import type { ApolloClient } from "@apollo/client";
import { i18n, NAMESPACE } from "../i18n.ts";
import { type FragmentOf, readFragment } from "gql.tada";
import { IssueFields, NodeLabelFields } from "./issues.gql.ts";
import { present, type CheckGroup } from "./model.ts";

export type Client = ApolloClient<object>;

export type GroupLabel = { label: string };

export type NodeLabel = {
  path: string;
  name: string;
  type: string;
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

export type Trail = { domain: string | undefined; group: string };

export function groupTrail(
  labels: Labels,
  groups: readonly CheckGroup[],
  groupUuid: string,
): Trail {
  const domain = groups.find((group) => group.uuid === groupUuid)?.domain?.title;
  return { domain, group: groupLabel(labels, groupUuid) };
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

type NodeFields = FragmentOf<typeof NodeLabelFields>;

export type LabelledTarget = {
  node: NodeFields | null | undefined;
  property?: string | null;
  propertyLabel?: string | null;
};

export const labelledTargets = (
  issues: readonly (FragmentOf<typeof IssueFields> | null)[],
): LabelledTarget[] =>
  present(issues).map((fields) => {
    const { target } = readFragment(IssueFields, fields);
    return {
      node: target.node,
      property: target.property,
      propertyLabel: target.propertyDefinition?.displayName,
    };
  });

function ownLabel(property: string, label: string | null | undefined, interfaceLanguage: string) {
  if (isLabel(property, label)) {
    return label;
  }
  return i18n.t(`properties.${property.replace(":", "_")}`, {
    ns: NAMESPACE,
    lng: interfaceLanguage,
    defaultValue: "",
  });
}

export function toLabels(
  groups: readonly CheckGroup[],
  targets: readonly LabelledTarget[],
  interfaceLanguage: string,
): Labels {
  const nodes = new Map<string, NodeLabel & { properties: Map<string, string> }>();
  for (const target of targets) {
    if (!target.node) {
      continue;
    }
    const node = readFragment(NodeLabelFields, target.node);
    const known = nodes.get(node.uuid) ?? {
      path: node.path,
      name: shorten(node.displayName ?? node.path),
      type: node.primaryNodeType.displayName ?? node.primaryNodeType.name ?? "",
      icon: iconUrl(node.primaryNodeType.icon),
      properties: new Map<string, string>(),
    };
    nodes.set(node.uuid, known);
    const label = target.property
      ? ownLabel(target.property, target.propertyLabel, interfaceLanguage)
      : "";
    if (target.property && label) {
      known.properties.set(target.property, label);
    }
  }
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
