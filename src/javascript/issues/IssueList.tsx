import {
  Button,
  ButtonToggle,
  Chip,
  Collapsible,
  Edit,
  Tab,
  TabItem,
  Typography,
  Visibility,
} from "@jahia/moonstone";
import { type ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import type { DomainTab, TreeNode } from "./domains.ts";
import type { ContentGroup, Counts, RuleGroup } from "./groupIssues.ts";
import { compactHtml } from "./compactHtml.ts";
import styles from "./IssueList.module.css";
import {
  checkLabel,
  type Labels,
  type NodeLabel,
  propertyLabel,
  ruleLabel,
  ruleTrail,
} from "./labels.ts";
import type { Issue, Rule } from "./model.ts";
import { issueLocators, lineLocators, type Locators, type Marked } from "./showInPage.ts";
import type { Expansion } from "./useExpansion.ts";

export type View = "content" | "check";

export type IssueActions = {
  edit?: (nodeUuid: string) => void;
  highlight?: (target: Locators) => Marked;
};

const FOLDED = 5;

export function ViewSwitch({ view, onChange }: { view: View; onChange: (view: View) => void }) {
  const { t } = useTranslation(NAMESPACE);
  return (
    <div className={styles.switch} title={t("issues.view.label")}>
      {(["content", "check"] as const).map((option) => (
        <ButtonToggle
          key={option}
          isPressed={view === option}
          label={t(`issues.view.${option}`)}
          onClick={() => onChange(option)}
        />
      ))}
    </div>
  );
}

function spokenCounts(
  t: (key: string, options: { count: number }) => string,
  { major, minor }: Counts,
) {
  return [
    ...(major > 0 ? [t("issues.spoken.major", { count: major })] : []),
    ...(minor > 0 ? [t("issues.spoken.minor", { count: minor })] : []),
  ].join(", ");
}

const CHIP_COLORS = { major: "danger", minor: "warning" } as const;

function CountChip({ severity, count }: { severity: keyof typeof CHIP_COLORS; count: number }) {
  const { t } = useTranslation(NAMESPACE);
  return (
    <Chip
      color={CHIP_COLORS[severity]}
      label={String(count)}
      title={t(`issues.severityHelp.${severity}`)}
      aria-hidden
    />
  );
}

function TabCounts({ major, minor, className }: Counts & { className?: string }) {
  return (
    <span className={`${styles.tabCounts} ${className ?? ""}`}>
      {major > 0 && <CountChip severity="major" count={major} />}
      {minor > 0 && <CountChip severity="minor" count={minor} />}
    </span>
  );
}

export function CountColumns({ counts, prefix = "" }: { counts: Counts; prefix?: string }) {
  const { t } = useTranslation(NAMESPACE);
  const spoken = spokenCounts(t, counts);
  return (
    <span className={styles.countColumns}>
      {(["major", "minor"] as const).map((severity) => (
        <span key={severity} className={styles.countColumn}>
          {counts[severity] > 0 && <CountChip severity={severity} count={counts[severity]} />}
        </span>
      ))}
      {spoken && <span className={styles.srOnly}>{`${prefix}${spoken}`}</span>}
    </span>
  );
}

export function DomainTabs({
  tabs,
  selected,
  onChange,
}: {
  tabs: readonly DomainTab[];
  selected: string | undefined;
  onChange: (key: string) => void;
}) {
  const { t } = useTranslation(NAMESPACE);
  return (
    <Tab className={styles.domains} role="tablist" aria-label={t("domains.label")}>
      {tabs.map((tab) => {
        const title = tab.title ?? t("domains.other");
        const spoken = spokenCounts(t, tab);
        return (
          <TabItem
            key={tab.key}
            role="tab"
            aria-selected={selected === tab.key}
            aria-label={spoken ? `${title}, ${spoken}` : title}
            label={title}
            // TabItem takes a string label: the chips go in its icon slot, moved after the label.
            icon={spoken ? <TabCounts major={tab.major} minor={tab.minor} /> : undefined}
            isSelected={selected === tab.key}
            onClick={() => onChange(tab.key)}
          />
        );
      })}
    </Tab>
  );
}

export function SeverityCounts({ major, minor }: Counts) {
  const { t } = useTranslation(NAMESPACE);
  return (
    <span className={styles.counts}>
      {major > 0 && (
        <Chip
          color="danger"
          label={t("issues.count.major", { count: major })}
          title={t("issues.severityHelp.major")}
        />
      )}
      {minor > 0 && (
        <Chip
          color="warning"
          label={t("issues.count.minor", { count: minor })}
          title={t("issues.severityHelp.minor")}
        />
      )}
    </span>
  );
}

function Folded<T>({
  items,
  render,
}: {
  items: readonly T[];
  render: (item: T, index: number) => ReactNode;
}) {
  const { t } = useTranslation(NAMESPACE);
  const [open, setOpen] = useState(false);
  const shown = open || items.length <= FOLDED + 1 ? items : items.slice(0, FOLDED);
  return (
    <>
      <ul className={styles.issues}>{shown.map(render)}</ul>
      {shown.length < items.length && (
        <Button
          className={styles.more}
          variant="ghost"
          size="small"
          label={t("issues.more", { count: items.length - shown.length })}
          onClick={() => setOpen(true)}
        />
      )}
    </>
  );
}

function Highlight({ actions, target }: { actions?: IssueActions; target: Locators | null }) {
  const { t } = useTranslation(NAMESPACE);
  const [marked, setMarked] = useState<Marked>();
  if (!actions?.highlight || !target) {
    return null;
  }
  const { highlight } = actions;
  return (
    <>
      <Button
        variant="ghost"
        size="small"
        icon={<Visibility />}
        label={t("issues.highlight")}
        title={target.editFrameSelector || target.selector || undefined}
        onClick={() => setMarked(highlight(target))}
      />
      {marked === "container" && (
        <Typography variant="caption" className={styles.note}>
          {t("issues.contained")}
        </Typography>
      )}
      {marked === null && (
        <Typography variant="caption" className={styles.note}>
          {t("issues.notFound")}
        </Typography>
      )}
    </>
  );
}

function EditButton({ actions, nodeUuid }: { actions?: IssueActions; nodeUuid: string | null }) {
  const { t } = useTranslation(NAMESPACE);
  if (!actions?.edit || !nodeUuid) {
    return null;
  }
  const { edit } = actions;
  return (
    <Button
      variant="ghost"
      size="small"
      icon={<Edit />}
      label={t("issues.edit")}
      onClick={() => edit(nodeUuid)}
    />
  );
}

function TypeIcon({ node }: { node: NodeLabel | undefined }) {
  return node?.icon ? <img className={styles.typeIcon} src={node.icon} alt="" /> : null;
}

type Where = { path?: string; node?: NodeLabel; property?: string };

function whereOf(labels: Labels, issue: Issue, showPath: boolean): Where {
  const { nodeUuid, property } = issue.target;
  const node = nodeUuid ? labels.nodes.get(nodeUuid) : undefined;
  return {
    path: showPath ? issue.path : undefined,
    node: node && node.path !== issue.path ? node : undefined,
    property: property ? propertyLabel(labels, nodeUuid, property) : undefined,
  };
}

const whereText = ({ path, node, property }: Where) =>
  [path, node?.name, property].filter(Boolean).join(" · ");

function WhereLine({ where: { path, node, property } }: { where: Where }) {
  const parts: ReactNode[] = [
    ...(path ? [path] : []),
    ...(node
      ? [
          <span key="node">
            <TypeIcon node={node} />
            {node.name}
          </span>,
        ]
      : []),
    ...(property ? [property] : []),
  ];
  return parts.length > 0 ? (
    <Typography variant="caption" className={styles.note}>
      {parts.flatMap((part, index) => (index === 0 ? [part] : [" · ", part]))}
    </Typography>
  ) : null;
}

const markupOf = ({ html = "", previous }: Issue, show: (html: string) => string) =>
  previous ? `${show(previous)} → ${show(html)}` : show(html);

/** Issues with the same text at the same place, which only a selector tells apart, as one line. */
function collapse(issues: readonly Issue[], whereOf: (issue: Issue) => Where) {
  const lines = new Map<string, { issue: Issue; count: number }>();
  for (const issue of issues) {
    const key = [issue.message, whereText(whereOf(issue)), issue.html ?? ""].join("\n");
    const line = lines.get(key);
    if (line) {
      line.count++;
    } else {
      lines.set(key, { issue, count: 1 });
    }
  }
  return [...lines.values()];
}

function IssueItem({
  issue,
  labels,
  where,
  actions,
  count = 1,
  trail,
  field,
  nodeButtons = false,
  pageUuid = null,
}: {
  issue: Issue;
  labels: Labels;
  where?: Where;
  actions?: IssueActions;
  count?: number;
  /** The domain and the rule of the issue, when the list mixes rules. */
  trail?: string;
  /** The label of the property of the issue, when the list mixes properties. */
  field?: string;
  /** The buttons of the node of the issue, when no head of a group carries them. */
  nodeButtons?: boolean;
  /** The node of an issue of the rendered page with no node of its own. */
  pageUuid?: string | null;
}) {
  const { t } = useTranslation(NAMESPACE);
  const nodePath = issue.target.nodeUuid ? labels.nodes.get(issue.target.nodeUuid)?.path : null;
  const plain = (text: string) => text.trim().replace(/\.$/, "").toLowerCase();
  // An axe-core message repeats the label of its check: under that label, the markup tells the issues apart.
  const repeats =
    !trail && plain(issue.message) === plain(checkLabel(labels, issue.ruleUuid, issue.checkId));
  return (
    <li
      className={`${styles.issue} ${issue.severity === "MAJOR" ? styles.issueMajor : styles.issueMinor}`}
    >
      <span className={styles.srOnly}>
        {t(`issues.severity.${issue.severity}`, { defaultValue: issue.severity })}
      </span>
      {(trail || field) && (
        <div className={styles.issueHead}>
          {trail && <Chip className={styles.trail} label={trail} title={trail} />}
          {field && (
            <Typography variant="caption" weight="semiBold">
              {field}
            </Typography>
          )}
        </div>
      )}
      {!(repeats && issue.html) && (
        <Typography>
          {count > 1 ? t("issues.times", { message: issue.message, count }) : issue.message}
        </Typography>
      )}
      {where && <WhereLine where={where} />}
      {issue.html && (
        <code className={styles.snippet} title={markupOf(issue, (html) => html)}>
          {markupOf(issue, compactHtml)}
        </code>
      )}
      {issue.ruleFailed && (
        <Typography variant="caption" className={styles.warning}>
          {t("issues.ruleFailed")}
        </Typography>
      )}
      <div className={styles.actions}>
        {nodeButtons && (
          <EditButton actions={actions} nodeUuid={issue.target.nodeUuid ?? pageUuid} />
        )}
        <Highlight
          actions={actions}
          target={(nodeButtons ? lineLocators : issueLocators)(issue, nodePath)}
        />
      </div>
    </li>
  );
}

export function RuleGroups({
  groups,
  labels,
  showPath,
  actions,
}: {
  groups: readonly RuleGroup[];
  labels: Labels;
  showPath: boolean;
  actions?: IssueActions;
}) {
  return groups.map((rule) => (
    <section key={rule.ruleUuid} className={styles.group}>
      <Typography variant="heading" weight="bold">
        {ruleLabel(labels, rule.ruleUuid)}
      </Typography>
      {rule.checks.map((check) => (
        <div key={check.checkId} className={styles.check}>
          <Typography variant="subheading" weight="semiBold">
            {checkLabel(labels, check.ruleUuid, check.checkId)} ({check.issues.length})
          </Typography>
          <Folded
            items={
              actions
                ? check.issues.map((issue) => ({ issue, count: 1 }))
                : collapse(check.issues, (issue) => whereOf(labels, issue, showPath))
            }
            render={({ issue, count }, index) => (
              <IssueItem
                key={`${issue.path}/${index}`}
                issue={issue}
                labels={labels}
                where={whereOf(labels, issue, showPath)}
                actions={actions}
                count={count}
              />
            )}
          />
        </div>
      ))}
    </section>
  ));
}

type RowVariant = "folder" | "content" | "check";

const ROW_STYLES: Record<RowVariant, string> = {
  folder: styles.folderRow,
  content: styles.contentRow,
  check: styles.checkRow,
};

function Row({
  rowKey,
  title,
  counts,
  variant,
  expansion,
  icon,
  children,
}: {
  rowKey: string;
  title: string;
  counts: Counts;
  variant: RowVariant;
  expansion: Expansion;
  icon?: ReactNode;
  children: ReactNode;
}) {
  const label = (
    <span className={styles.rowLabel}>
      {icon}
      <span className={styles.rowTitle} title={title}>
        {title}
      </span>
      <CountColumns counts={counts} prefix=", " />
    </span>
  );
  return (
    <Collapsible
      id={`content-governance-row-${rowKey}`}
      className={`${styles.row} ${ROW_STYLES[variant]}`}
      // Collapsible types its label as a string, and renders it in a Typography that takes a node.
      label={label as unknown as string}
      isExpanded={expansion.isOpen(rowKey)}
      onClick={() => expansion.toggle(rowKey)}
    >
      {children}
    </Collapsible>
  );
}

function RuleLine({
  labels,
  ruleUuid,
  checkId,
}: {
  labels: Labels;
  ruleUuid: string;
  checkId: string;
}) {
  const rule = ruleLabel(labels, ruleUuid);
  return rule === checkLabel(labels, ruleUuid, checkId) ? null : (
    <Typography variant="caption" className={styles.ruleLine}>
      {rule}
    </Typography>
  );
}

export function CheckTree({
  nodes,
  labels,
  expansion,
  actions,
  pageUuid = null,
}: {
  nodes: readonly TreeNode[];
  labels: Labels;
  expansion: Expansion;
  actions?: IssueActions;
  pageUuid?: string | null;
}) {
  const { t } = useTranslation(NAMESPACE);
  return nodes.map((node) => {
    if (node.kind === "folder") {
      return (
        <Row
          key={node.key}
          rowKey={node.key}
          title={node.title}
          counts={node}
          variant="folder"
          expansion={expansion}
        >
          <CheckTree
            nodes={node.children}
            labels={labels}
            expansion={expansion}
            actions={actions}
            pageUuid={pageUuid}
          />
        </Row>
      );
    }
    const title = checkLabel(labels, node.ruleUuid, node.checkId);
    if (node.issues.length === 0) {
      return (
        <div key={node.key} className={styles.emptyRow}>
          <Typography className={styles.note}>{title}</Typography>
          <Typography variant="caption" className={styles.note}>
            {t("issues.noIssue")}
          </Typography>
        </div>
      );
    }
    return (
      <Row
        key={node.key}
        rowKey={node.key}
        title={title}
        counts={node}
        variant="check"
        expansion={expansion}
      >
        <div className={styles.check}>
          <RuleLine labels={labels} ruleUuid={node.ruleUuid} checkId={node.checkId} />
          <Folded
            items={node.issues}
            render={(issue, index) => (
              <IssueItem
                key={`${node.key}/${index}`}
                issue={issue}
                labels={labels}
                where={whereOf(labels, issue, false)}
                actions={actions}
                nodeButtons
                pageUuid={pageUuid}
              />
            )}
          />
        </div>
      </Row>
    );
  });
}

export const contentKey = (group: ContentGroup) => `content:${group.key}`;

export function ContentGroups({
  groups,
  rules,
  labels,
  expansion,
  actions,
}: {
  groups: readonly ContentGroup[];
  rules: readonly Rule[];
  labels: Labels;
  expansion: Expansion;
  actions?: IssueActions;
}) {
  return groups.map((group) => {
    const node = group.nodeUuid ? labels.nodes.get(group.nodeUuid) : undefined;
    const isMainResource = !node || node.path === group.path;
    return (
      <Row
        key={group.key}
        rowKey={contentKey(group)}
        title={node?.name ?? group.path}
        counts={group}
        variant="content"
        expansion={expansion}
        icon={<TypeIcon node={node} />}
      >
        <div className={styles.check}>
          <div className={`${styles.actions} ${styles.groupActions}`}>
            <EditButton actions={actions} nodeUuid={group.nodeUuid} />
            <Highlight
              actions={actions}
              target={isMainResource ? null : { nodePath: node?.path }}
            />
          </div>
          <Folded
            items={group.issues}
            render={(issue, index) => (
              <IssueItem
                key={`${group.key}/${index}`}
                issue={issue}
                labels={labels}
                actions={actions}
                trail={ruleTrail(labels, rules, issue.ruleUuid)}
                field={
                  issue.target.property
                    ? propertyLabel(labels, group.nodeUuid, issue.target.property)
                    : undefined
                }
              />
            )}
          />
        </div>
      </Row>
    );
  });
}
