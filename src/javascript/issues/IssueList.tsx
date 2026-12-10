import {
  Button,
  ButtonGroup,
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
import type { DomainTab, Section, TreeNode } from "./domains.ts";
import type { ContentGroup, Counts, RuleGroup } from "./groupIssues.ts";
import { compactHtml } from "./compactHtml.ts";
import styles from "./IssueList.module.css";
import { checkLabel, type Labels, propertyLabel, ruleLabel } from "./labels.ts";
import type { Issue } from "./model.ts";
import type { Expansion } from "./useExpansion.ts";

export type View = "content" | "rule";

export type IssueActions = {
  /** Opens the content of the issue in Content Editor. */
  edit?: (nodeUuid: string) => void;
  /** Marks the element or the content of the issue in the page; false when it is not there. */
  highlight?: (target: { selector?: string | null; nodePath?: string | null }) => boolean;
};

const FOLDED = 5;

export function ViewSwitch({ view, onChange }: { view: View; onChange: (view: View) => void }) {
  const { t } = useTranslation(NAMESPACE);
  return (
    <ButtonGroup variant="outlined" className={styles.switch} aria-label={t("issues.view.label")}>
      {(["content", "rule"] as const).map((option) => (
        <Button
          key={option}
          // ButtonGroup gives every button its variant and color: the class marks the selected one.
          className={view === option ? styles.selected : undefined}
          aria-pressed={view === option}
          label={t(`issues.view.${option}`)}
          onClick={() => onChange(option)}
        />
      ))}
    </ButtonGroup>
  );
}

/** The counts as words, such as "2 major, 1 minor", for a tooltip or a screen reader. */
function countsText(
  t: (key: string, options: { count: number }) => string,
  { major, minor }: Counts,
) {
  return [
    ...(major > 0 ? [t("issues.count.major", { count: major })] : []),
    ...(minor > 0 ? [t("issues.count.minor", { count: minor })] : []),
  ].join(", ");
}

/** The counts as one pill, major on its red side and minor on its yellow side. */
function CountPill({
  major,
  minor,
  title,
  className,
}: Counts & { title: string; className?: string }) {
  return (
    <span className={`${styles.pill} ${className ?? ""}`} title={title} aria-hidden>
      {major > 0 && <span className={styles.major}>{major}</span>}
      {minor > 0 && <span className={styles.minor}>{minor}</span>}
    </span>
  );
}

/** One tab for each domain, its title followed by its counts. */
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
        const counts = countsText(t, tab);
        return (
          <TabItem
            key={tab.key}
            role="tab"
            aria-selected={selected === tab.key}
            aria-label={counts ? `${title}, ${counts}` : title}
            label={title}
            // TabItem takes a string label: the pill goes in its icon slot, moved after the label.
            icon={
              counts ? (
                <CountPill
                  major={tab.major}
                  minor={tab.minor}
                  title={counts}
                  className={styles.tabPill}
                />
              ) : undefined
            }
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
      {major > 0 && <Chip color="danger" label={t("issues.count.major", { count: major })} />}
      {minor > 0 && <Chip color="warning" label={t("issues.count.minor", { count: minor })} />}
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

function Highlight({
  actions,
  selector,
  nodePath,
}: {
  actions?: IssueActions;
  selector?: string | null;
  nodePath?: string | null;
}) {
  const { t } = useTranslation(NAMESPACE);
  const [missing, setMissing] = useState(false);
  if (!actions?.highlight || (!selector && !nodePath)) {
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
        onClick={() => setMissing(!highlight({ selector, nodePath }))}
      />
      {missing && (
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

/** Where an issue points: the content and its field, or the main resource itself. */
function whereOf(labels: Labels, issue: Issue, showPath: boolean): string | undefined {
  const { nodeUuid, property } = issue.target;
  const node = nodeUuid ? labels.nodes.get(nodeUuid) : undefined;
  const parts = [
    ...(showPath ? [issue.path] : []),
    ...(node && node.path !== issue.path ? [node.name] : []),
    ...(property ? [propertyLabel(labels, nodeUuid, property)] : []),
  ];
  return parts.length > 0 ? parts.join(" · ") : undefined;
}

/** Issues with the same text at the same place, which only a selector tells apart, as one line. */
function collapse(issues: readonly Issue[], whereOf: (issue: Issue) => string | undefined) {
  const lines = new Map<string, { issue: Issue; count: number }>();
  for (const issue of issues) {
    const key = [issue.message, whereOf(issue), issue.html ?? ""].join("\n");
    const line = lines.get(key);
    if (line) {
      line.count++;
    } else {
      lines.set(key, { issue, count: 1 });
    }
  }
  return [...lines.values()];
}

/** The issues of one content, check by check, in the order of the issues. */
function byCheck(issues: readonly Issue[]) {
  const checks = new Map<string, Issue[]>();
  for (const issue of issues) {
    const key = `${issue.ruleUuid}/${issue.checkId}`;
    checks.set(key, [...(checks.get(key) ?? []), issue]);
  }
  return [...checks.entries()];
}

/** One issue: its severity is the color of its left border, and a word for screen readers. */
function IssueItem({
  issue,
  labels,
  where,
  actions,
  count = 1,
}: {
  issue: Issue;
  labels: Labels;
  where?: string;
  actions?: IssueActions;
  count?: number;
}) {
  const { t } = useTranslation(NAMESPACE);
  const nodePath = issue.target.nodeUuid ? labels.nodes.get(issue.target.nodeUuid)?.path : null;
  const plain = (text: string) => text.trim().replace(/\.$/, "").toLowerCase();
  // An axe-core message repeats the label of its check: the markup tells the issues apart.
  const repeats = plain(issue.message) === plain(checkLabel(labels, issue.ruleUuid, issue.checkId));
  return (
    <li
      className={`${styles.issue} ${issue.severity === "MAJOR" ? styles.issueMajor : styles.issueMinor}`}
    >
      <span className={styles.srOnly}>
        {t(`issues.severity.${issue.severity}`, { defaultValue: issue.severity })}
      </span>
      {!(repeats && issue.html) && (
        <Typography>
          {count > 1 ? t("issues.times", { message: issue.message, count }) : issue.message}
        </Typography>
      )}
      {where && (
        <Typography variant="caption" className={styles.note}>
          {where}
        </Typography>
      )}
      {issue.html && (
        <code className={styles.snippet} title={issue.html}>
          {compactHtml(issue.html)}
        </code>
      )}
      {issue.ruleFailed && (
        <Typography variant="caption" className={styles.warning}>
          {t("issues.ruleFailed")}
        </Typography>
      )}
      <div className={styles.actions}>
        <Highlight
          actions={actions}
          selector={issue.target.selector}
          nodePath={issue.target.selector || issue.target.property ? null : nodePath}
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
  return groups.map((rule) => {
    const advice = labels.rules.get(rule.ruleUuid)?.advice;
    return (
      <section key={rule.ruleUuid} className={styles.group}>
        <Typography variant="heading" weight="bold">
          {ruleLabel(labels, rule.ruleUuid)}
        </Typography>
        {advice && (
          <Typography variant="caption" className={styles.advice}>
            {advice}
          </Typography>
        )}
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
    );
  });
}

/**
 * The sections of a domain: a folder of the second level with its rules, or a rule of the tab. A
 * folder with one rule shows the rule alone, whose title says more than the folder's.
 */
export function Sections({
  sections,
  labels,
  showPath,
  actions,
}: {
  sections: readonly Section[];
  labels: Labels;
  showPath: boolean;
  actions?: IssueActions;
}) {
  return sections.map((section) =>
    section.kind === "rule" || section.rules.length === 1 ? (
      <RuleGroups
        key={section.key}
        groups={section.kind === "rule" ? [section.rule] : section.rules}
        labels={labels}
        showPath={showPath}
        actions={actions}
      />
    ) : (
      <section key={section.key} className={styles.section}>
        <Typography variant="heading" weight="bold">
          {section.title}
        </Typography>
        <RuleGroups groups={section.rules} labels={labels} showPath={showPath} actions={actions} />
      </section>
    ),
  );
}

type RowVariant = "folder" | "content" | "check";

const ROW_STYLES: Record<RowVariant, string> = {
  folder: styles.folderRow,
  content: styles.contentRow,
  check: styles.checkRow,
};

/** A collapsible row: the count pill, then the title, with the counts in words for screen readers. */
function Row({
  rowKey,
  title,
  counts,
  variant,
  expansion,
  children,
}: {
  rowKey: string;
  title: string;
  counts: Counts;
  variant: RowVariant;
  expansion: Expansion;
  children: ReactNode;
}) {
  const { t } = useTranslation(NAMESPACE);
  const words = countsText(t, counts);
  const label = (
    <span className={styles.rowLabel}>
      {words && <CountPill major={counts.major} minor={counts.minor} title={words} />}
      <span className={styles.rowTitle} title={title}>
        {title}
      </span>
      {words && <span className={styles.srOnly}>{`, ${words}`}</span>}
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

/** The keys of the rows of a tree that open: its folders, and its checks that found issues. */
export const treeKeys = (nodes: readonly TreeNode[]): string[] =>
  nodes.flatMap((node) =>
    node.kind === "folder"
      ? [node.key, ...treeKeys(node.children)]
      : node.issues.length > 0
        ? [node.key]
        : [],
  );

/** The rule of an open check, when its title says more than the check, and the advice of the rule. */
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
  const advice = labels.rules.get(ruleUuid)?.advice;
  const lines = [
    ...(rule === checkLabel(labels, ruleUuid, checkId) ? [] : [rule]),
    ...(advice ? [advice] : []),
  ];
  return lines.length > 0 ? (
    <Typography variant="caption" className={styles.advice}>
      {lines.join(" · ")}
    </Typography>
  ) : null;
}

/** The folders and checks of a tab, each a collapsible row; a check that found nothing does not open. */
export function CheckTree({
  nodes,
  labels,
  expansion,
  actions,
}: {
  nodes: readonly TreeNode[];
  labels: Labels;
  expansion: Expansion;
  actions?: IssueActions;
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
              />
            )}
          />
        </div>
      </Row>
    );
  });
}

export const contentKey = (group: ContentGroup) => `content:${group.key}`;

/** One collapsible row for each content, then its checks and their issues once opened. */
export function ContentGroups({
  groups,
  labels,
  expansion,
  actions,
}: {
  groups: readonly ContentGroup[];
  labels: Labels;
  expansion: Expansion;
  actions?: IssueActions;
}) {
  const { t } = useTranslation(NAMESPACE);
  return groups.map((group) => {
    const node = group.nodeUuid ? labels.nodes.get(group.nodeUuid) : undefined;
    const isMainResource = !node || node.path === group.path;
    const name = node?.name ?? group.path;
    const field = group.property
      ? propertyLabel(labels, group.nodeUuid, group.property)
      : undefined;
    const title = field
      ? `${field} · ${name}`
      : isMainResource
        ? t("issues.mainResource", { name })
        : name;
    return (
      <Row
        key={group.key}
        rowKey={contentKey(group)}
        title={title}
        counts={group}
        variant="content"
        expansion={expansion}
      >
        <div className={styles.check}>
          <div className={styles.actions}>
            {(field || !isMainResource) && (
              <EditButton actions={actions} nodeUuid={group.nodeUuid} />
            )}
            {!isMainResource && <Highlight actions={actions} nodePath={node?.path} />}
          </div>
          {byCheck(group.issues).map(([key, issues]) => (
            <div key={key} className={styles.check}>
              <Typography weight="semiBold">
                {`${checkLabel(labels, issues[0].ruleUuid, issues[0].checkId)} · ${ruleLabel(labels, issues[0].ruleUuid)}`}
                {issues.length > 1 && ` (${issues.length})`}
              </Typography>
              <Folded
                items={issues}
                render={(issue, index) => (
                  <IssueItem
                    key={`${key}/${index}`}
                    issue={issue}
                    labels={{ ...labels, nodes: new Map() }}
                    actions={actions}
                  />
                )}
              />
            </div>
          ))}
        </div>
      </Row>
    );
  });
}
