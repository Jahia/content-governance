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
import { type MouseEvent, type ReactNode, useEffect, useRef, useState } from "react";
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
  type Trail,
} from "./labels.ts";
import type { Issue, Rule } from "./model.ts";
import { issueLocators, lineLocators, type Locators, type Marked } from "./showInPage.ts";
import type { Expansion } from "./useExpansion.ts";
import { reveal, useScrollingBar } from "./useScrollingBar.ts";

export type View = "content" | "check";

export type IssueActions = {
  edit?: (nodeUuid: string) => void;
  show?: (target: Locators, severity: string) => Promise<Marked>;
  /** Shows what Show shows without scrolling to it, and null stops. */
  hover?: (target: Locators | null, severity: string) => void;
};

/** The pointer over an element shows what Show shows, until it leaves or the element unmounts. */
function useHover(actions: IssueActions | undefined, target: Locators | null, severity: string) {
  const hovering = useRef(false);
  const hover = actions?.hover;
  useEffect(
    () => () => {
      if (hovering.current) {
        hover?.(null, severity);
      }
    },
    [hover, severity],
  );
  if (!hover || !target) {
    return {};
  }
  return {
    onMouseEnter: () => {
      hovering.current = true;
      hover(target, severity);
    },
    onMouseLeave: () => {
      hovering.current = false;
      hover(null, severity);
    },
  };
}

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
  const bar = useRef<HTMLDivElement>(null);
  const hidden = useScrollingBar(bar);
  useEffect(() => {
    const tab = bar.current?.querySelector('[aria-selected="true"]');
    if (bar.current && tab) {
      reveal(bar.current, tab);
    }
  }, [selected]);
  return (
    // Tab drops its ref: a wrapper scrolls the tabs.
    <div
      ref={bar}
      className={styles.domainBar}
      data-hidden={hidden}
      onFocus={(event) => bar.current && reveal(bar.current, event.target)}
    >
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
    </div>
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

function ShowButton({
  actions,
  target,
  severity,
  onMarked,
}: {
  actions?: IssueActions;
  target: Locators | null;
  severity: string;
  onMarked: (marked: Marked) => void;
}) {
  const { t } = useTranslation(NAMESPACE);
  if (!actions?.show || !target) {
    return null;
  }
  const { show } = actions;
  return (
    <Button
      variant="ghost"
      size="small"
      icon={<Visibility />}
      label={t("issues.show")}
      aria-label={t("issues.highlight")}
      title={target.editFrameSelector || target.selector || undefined}
      onClick={() => show(target, severity).then(onMarked)}
    />
  );
}

function MarkNote({ marked, className = "" }: { marked: Marked | undefined; className?: string }) {
  const { t } = useTranslation(NAMESPACE);
  if (marked === undefined || marked === "element") {
    return null;
  }
  return (
    <Typography variant="caption" className={`${styles.note} ${className}`}>
      {t(marked === "container" ? "issues.contained" : "issues.notFound")}
    </Typography>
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

function NodePlace({
  node,
  fallback,
  property,
}: {
  node: NodeLabel | undefined;
  fallback: string;
  property?: string;
}) {
  return (
    <Typography variant="caption" weight="semiBold" className={styles.place}>
      <TypeIcon node={node} />
      <span>
        <strong>{node?.name ?? fallback}</strong>
        {property && ` › ${property}`}
      </span>
    </Typography>
  );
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
  nodeButtons = false,
  pageUuid = null,
}: {
  issue: Issue;
  labels: Labels;
  where?: Where;
  actions?: IssueActions;
  count?: number;
  /** By content: the domain and the rule of the issue, and the label of its property starts the message. */
  trail?: Trail;
  /** By check: the node of the issue and its buttons, as no head of a group names it. */
  nodeButtons?: boolean;
  /** The main resource, the node of an issue with no node of its own. */
  pageUuid?: string | null;
}) {
  const { t } = useTranslation(NAMESPACE);
  const [marked, setMarked] = useState<Marked>();
  const { nodeUuid, property } = issue.target;
  const nodePath = nodeUuid ? labels.nodes.get(nodeUuid)?.path : null;
  const field = property ? propertyLabel(labels, nodeUuid ?? pageUuid, property) : undefined;
  const plain = (text: string) => text.trim().replace(/\.$/, "").toLowerCase();
  // An axe-core message repeats the label of its check: under that label, the markup tells the issues apart.
  const repeats =
    !trail && plain(issue.message) === plain(checkLabel(labels, issue.ruleUuid, issue.checkId));
  const message = count > 1 ? t("issues.times", { message: issue.message, count }) : issue.message;
  const head = trail ? (
    <Typography
      variant="caption"
      weight="semiBold"
      isNowrap
      className={styles.trail}
      title={[...trail.domains, trail.rule].join(" › ")}
    >
      {trail.domains.length > 0 && (
        <>
          <strong>{trail.domains.join(" › ")}</strong>
          {" › "}
        </>
      )}
      {trail.rule}
    </Typography>
  ) : nodeButtons ? (
    <NodePlace
      node={labels.nodes.get(nodeUuid ?? pageUuid ?? "")}
      fallback={issue.path}
      property={field}
    />
  ) : null;
  const target = (nodeButtons ? lineLocators : issueLocators)(issue, nodePath);
  // An issue with no Show hovers its node, which is the node of its group in By content.
  const hover = useHover(actions, lineLocators(issue, nodePath), issue.severity);
  const headed = Boolean(head || actions);
  return (
    <li
      className={`${styles.issue} ${issue.severity === "MAJOR" ? styles.issueMajor : styles.issueMinor} ${headed ? styles.headed : ""}`}
      {...hover}
    >
      <span className={styles.srOnly}>
        {t(`issues.severity.${issue.severity}`, { defaultValue: issue.severity })}
      </span>
      {headed && (
        <div className={styles.issueHead}>
          {head}
          <div className={styles.actions}>
            {nodeButtons && <EditButton actions={actions} nodeUuid={nodeUuid ?? pageUuid} />}
            <ShowButton
              actions={actions}
              target={target}
              severity={issue.severity}
              onMarked={setMarked}
            />
          </div>
        </div>
      )}
      <MarkNote marked={marked} />
      {!(repeats && issue.html) && (
        <Typography>
          {trail && field && (
            <>
              <strong>{field}</strong>
              {t("issues.fieldSeparator")}
            </>
          )}
          {message}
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
  actions,
  target = null,
  severity = "",
  children,
}: {
  rowKey: string;
  title: string;
  counts: Counts;
  variant: RowVariant;
  expansion: Expansion;
  icon?: ReactNode;
  actions?: IssueActions;
  /** What the pointer over the head of the row shows. */
  target?: Locators | null;
  severity?: string;
  children: ReactNode;
}) {
  const { onMouseEnter, onMouseLeave } = useHover(actions, target, severity);
  // Collapsible passes its props to its root, which holds the content: the head is its button.
  const onHead = (handler?: () => void) =>
    handler &&
    ((event: MouseEvent<HTMLDivElement>) => {
      const head = event.currentTarget.querySelector(":scope > button");
      if (head?.contains(event.target as Node) && !head.contains(event.relatedTarget as Node)) {
        handler();
      }
    });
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
      onMouseOver={onHead(onMouseEnter)}
      onMouseOut={onHead(onMouseLeave)}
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

function GroupActions({
  actions,
  nodeUuid,
  target,
  severity,
}: {
  actions?: IssueActions;
  nodeUuid: string | null;
  target: Locators | null;
  severity: string;
}) {
  const [marked, setMarked] = useState<Marked>();
  return (
    <div className={`${styles.actions} ${styles.groupActions}`}>
      <EditButton actions={actions} nodeUuid={nodeUuid} />
      <ShowButton actions={actions} target={target} severity={severity} onMarked={setMarked} />
      <MarkNote marked={marked} className={styles.noteLine} />
    </div>
  );
}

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
    const target = isMainResource ? null : { nodePath: node.path };
    const severity = group.major > 0 ? "MAJOR" : "MINOR";
    return (
      <Row
        key={group.key}
        rowKey={contentKey(group)}
        title={node?.name ?? group.path}
        counts={group}
        variant="content"
        expansion={expansion}
        icon={<TypeIcon node={node} />}
        actions={actions}
        target={target}
        severity={severity}
      >
        <div className={styles.check}>
          <GroupActions
            actions={actions}
            nodeUuid={group.nodeUuid}
            target={target}
            severity={severity}
          />
          <Folded
            items={group.issues}
            render={(issue, index) => (
              <IssueItem
                key={`${group.key}/${index}`}
                issue={issue}
                labels={labels}
                actions={actions}
                trail={ruleTrail(labels, rules, issue.ruleUuid)}
                pageUuid={group.nodeUuid}
              />
            )}
          />
        </div>
      </Row>
    );
  });
}
