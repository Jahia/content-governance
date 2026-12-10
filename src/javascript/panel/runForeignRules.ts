import type { AxeResults, RunOptions } from "axe-core";

export type ForeignRule = {
  uuid: string;
  nodeType: string;
  checks: readonly ({ id: string } | null)[];
  properties: readonly ({ key: string; value: string | null } | null)[];
};

type Entry = { key: string; value: string };

export type ForeignIssue = {
  ruleUuid: string;
  checkId: string;
  nodeUuid: string;
  locator?: Entry[];
  data: Entry[];
};

export type ForeignOutcome = {
  issues: ForeignIssue[];
  ranRuleUuids: string[];
  failedRuleUuids: string[];
};

type AxeWindow = Window & {
  axe?: { run: (context: Document, options: RunOptions) => Promise<AxeResults> };
};

const LOAD_TIMEOUT = 60_000;
// The bounds of ForeignRunner and AxeInspector on the server.
const MAX_ISSUES = 1000;
const MAX_LENGTH = 2000;

const clip = (value: string) => value.slice(0, MAX_LENGTH);
const toAxeId = (checkId: string) => checkId.replace(/[A-Z]/g, (c) => `-${c.toLowerCase()}`);
const toCheckId = (axeId: string) => axeId.replace(/-([a-z])/g, (_, c: string) => c.toUpperCase());
const enabledChecks = (rule: ForeignRule) =>
  rule.checks.flatMap((check) => (check ? [check.id] : []));

export async function runForeignRules(
  url: string,
  rules: readonly ForeignRule[],
  mainResourceUuid: string,
): Promise<ForeignOutcome> {
  const outcome: ForeignOutcome = { issues: [], ranRuleUuids: [], failedRuleUuids: [] };
  const frame = document.createElement("iframe");
  frame.setAttribute("aria-hidden", "true");
  frame.tabIndex = -1;
  frame.style.cssText =
    "position:fixed;left:-10000px;top:0;width:1280px;height:900px;border:0;pointer-events:none";
  try {
    const win = await load(frame, url);
    for (const rule of rules) {
      try {
        const issues = await runRule(rule, win, mainResourceUuid);
        outcome.issues.push(...issues);
        outcome.ranRuleUuids.push(rule.uuid);
      } catch (error) {
        console.warn(`Content governance: foreign rule ${rule.uuid} could not run`, error);
        outcome.failedRuleUuids.push(rule.uuid);
      }
    }
  } catch (error) {
    console.warn("Content governance: the page could not be rendered for the foreign rules", error);
    return { issues: [], ranRuleUuids: [], failedRuleUuids: rules.map((rule) => rule.uuid) };
  } finally {
    frame.remove();
  }
  return withinBounds(outcome);
}

function load(frame: HTMLIFrameElement, url: string): Promise<AxeWindow> {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(
      () => reject(new Error("The page took too long to load")),
      LOAD_TIMEOUT,
    );
    frame.addEventListener("load", () => {
      clearTimeout(timer);
      const win = frame.contentWindow as AxeWindow | null;
      const navigation = win?.performance.getEntriesByType("navigation")[0] as
        | PerformanceNavigationTiming
        | undefined;
      if (!win?.document.documentElement || (navigation?.responseStatus ?? 200) >= 400) {
        reject(
          new Error(`The page did not render: ${navigation?.responseStatus ?? "no document"}`),
        );
      } else {
        resolve(win);
      }
    });
    frame.src = url;
    document.body.append(frame);
  });
}

async function runRule(
  rule: ForeignRule,
  win: AxeWindow,
  nodeUuid: string,
): Promise<ForeignIssue[]> {
  switch (rule.nodeType) {
    case "contentgovernance:axeRule":
      return runAxe(rule, win, nodeUuid);
    case "contentgovernance:pageWeightRule":
      return measureWeight(rule, win, nodeUuid);
    default:
      throw new Error(`No foreign runner for ${rule.nodeType}`);
  }
}

async function runAxe(
  rule: ForeignRule,
  win: AxeWindow,
  nodeUuid: string,
): Promise<ForeignIssue[]> {
  const checkIds = enabledChecks(rule);
  if (checkIds.length === 0) {
    return [];
  }
  if (!win.axe) {
    const { default: source } = await import("axe-core/axe.min.js?raw");
    const script = win.document.createElement("script");
    script.textContent = source;
    win.document.head.append(script);
  }
  if (!win.axe) {
    throw new Error("axe-core did not start in the page");
  }
  const results = await win.axe.run(win.document, {
    runOnly: { type: "rule", values: checkIds.map(toAxeId) },
    resultTypes: ["violations"],
    iframes: false,
  });
  return results.violations.flatMap((violation) => {
    const checkId = toCheckId(violation.id);
    return checkIds.includes(checkId)
      ? violation.nodes.map((node) => ({
          ruleUuid: rule.uuid,
          checkId,
          nodeUuid,
          locator: [{ key: "selector", value: clip(node.target.flat().join(" ")) }],
          data: [{ key: "html", value: clip(node.html) }],
        }))
      : [];
  });
}

function measureWeight(rule: ForeignRule, win: Window, nodeUuid: string): ForeignIssue[] {
  const maxBytes = Number(rule.properties.find((entry) => entry?.key === "maxBytes")?.value);
  if (!Number.isFinite(maxBytes)) {
    throw new Error("The rule has no maxBytes");
  }
  if (!enabledChecks(rule).includes("tooHeavy")) {
    return [];
  }
  const sizeOf = (entry: PerformanceResourceTiming) =>
    entry.transferSize || entry.encodedBodySize || 0;
  const navigation = win.performance.getEntriesByType("navigation") as PerformanceResourceTiming[];
  const resources = win.performance.getEntriesByType("resource") as PerformanceResourceTiming[];
  const totalBytes = [...navigation, ...resources].reduce((sum, entry) => sum + sizeOf(entry), 0);
  return totalBytes > maxBytes
    ? [
        {
          ruleUuid: rule.uuid,
          checkId: "tooHeavy",
          nodeUuid,
          data: [
            { key: "totalBytes", value: String(totalBytes) },
            { key: "requests", value: String(resources.length + navigation.length) },
          ],
        },
      ]
    : [];
}

function withinBounds(outcome: ForeignOutcome): ForeignOutcome {
  if (outcome.issues.length <= MAX_ISSUES) {
    return outcome;
  }
  const tooMany = new Set(outcome.issues.map((issue) => issue.ruleUuid));
  return {
    issues: [],
    ranRuleUuids: outcome.ranRuleUuids.filter((uuid) => !tooMany.has(uuid)),
    failedRuleUuids: [...outcome.failedRuleUuids, ...tooMany],
  };
}
