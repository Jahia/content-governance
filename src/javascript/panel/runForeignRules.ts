import type { AxeResults, RunOptions } from "axe-core";
import { runEcodesign } from "./checks/ecodesign.ts";
import { runGeoPage } from "./checks/geoPage.ts";
import {
  clip,
  enabledChecks,
  type ForeignIssue,
  type ForeignRule,
  type Page,
} from "./checks/page.ts";
import { runPageHtml } from "./checks/pageHtml.ts";
import { runSeoTags } from "./checks/seoTags.ts";
import { runTemplateLabels } from "./checks/templateLabels.ts";

export type { ForeignIssue, ForeignRule } from "./checks/page.ts";

export type ForeignOutcome = {
  issues: ForeignIssue[];
  ranRuleUuids: string[];
  failedRuleUuids: string[];
};

type AxeWindow = Window & {
  axe?: { run: (context: Document, options: RunOptions) => Promise<AxeResults> };
};

const LOAD_TIMEOUT = 60_000;
// The bound of ForeignRunner on the server.
const MAX_ISSUES = 1000;

// The axe rule label would take the name of the label of every rule, so its check is fieldLabel.
const FIELD_LABEL = "fieldLabel";

export const toAxeId = (checkId: string) =>
  checkId === FIELD_LABEL ? "label" : checkId.replace(/[A-Z]/g, (c) => `-${c.toLowerCase()}`);
export const toCheckId = (axeId: string) =>
  axeId === "label" ? FIELD_LABEL : axeId.replace(/-([a-z])/g, (_, c: string) => c.toUpperCase());

const RUNNERS: Record<
  string,
  (rule: ForeignRule, page: Page) => ForeignIssue[] | Promise<ForeignIssue[]>
> = {
  "contentgovernance:axeRule": runAxe,
  "contentgovernance:pageHtmlRule": runPageHtml,
  "contentgovernance:seoTagsRule": runSeoTags,
  "contentgovernance:templateLabelsRule": runTemplateLabels,
  "contentgovernance:ecodesignRule": runEcodesign,
  "contentgovernance:geoPageRule": runGeoPage,
};

/** The content language of a render URL, such as fr in /cms/render/default/fr/sites/digitall/home.html. */
export const languageOf = (url: string) => /\/render\/[^/]+\/([^/]+)\//.exec(url)?.[1] ?? "";

export async function runForeignRules(
  url: string,
  rules: readonly ForeignRule[],
  mainResourceUuid: string,
  language: string,
): Promise<ForeignOutcome> {
  const outcome: ForeignOutcome = { issues: [], ranRuleUuids: [], failedRuleUuids: [] };
  const frame = document.createElement("iframe");
  frame.setAttribute("aria-hidden", "true");
  frame.tabIndex = -1;
  frame.style.cssText =
    "position:fixed;left:-10000px;top:0;width:1280px;height:900px;border:0;pointer-events:none";
  try {
    const win = await load(frame, url);
    const page: Page = {
      win,
      doc: win.document,
      url,
      language,
      nodeUuid: mainResourceUuid,
    };
    for (const rule of rules) {
      try {
        const run = RUNNERS[rule.nodeType];
        if (!run) {
          throw new Error(`No foreign runner for ${rule.nodeType}`);
        }
        outcome.issues.push(...(await run(rule, page)));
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

async function runAxe(rule: ForeignRule, page: Page): Promise<ForeignIssue[]> {
  const checkIds = enabledChecks(rule);
  if (checkIds.length === 0) {
    return [];
  }
  const win = page.win as AxeWindow;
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
          nodeUuid: page.nodeUuid,
          locator: [{ key: "selector", value: clip(node.target.flat().join(" ")) }],
          data: [{ key: "html", value: clip(node.html) }],
        }))
      : [];
  });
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
