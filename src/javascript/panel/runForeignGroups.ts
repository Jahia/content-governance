import type { AxeResults, NodeResult, RunOptions } from "axe-core";
import { runEcodesign } from "./checks/ecodesign.ts";
import {
  clip,
  enabledChecks,
  type ForeignIssue,
  type ForeignCheckGroup,
  markup,
  type Page,
} from "./checks/page.ts";
import { findNodes, type NodeUuids } from "./editFrame.ts";

export type { ForeignIssue, ForeignCheckGroup } from "./checks/page.ts";

export type SentIssue = Omit<ForeignIssue, "element">;

export type ForeignOutcome = {
  issues: SentIssue[];
  ranGroupUuids: string[];
  failedGroupUuids: string[];
};

export type Nodes = { editFrameUrl: string; uuids: NodeUuids };

type AxeWindow = Window & {
  axe?: {
    run: (context: Document, options: RunOptions) => Promise<AxeResults>;
    getRules: () => { ruleId: string }[];
  };
};

const LOAD_TIMEOUT = 60_000;
const RESOURCE_BUFFER = 10_000;
// Keep in step with ForeignRunner.MAX_PER_CHECK on the server.
const MAX_PER_CHECK = 100;

// A property label would clash with the label of the group.
const FIELD_LABEL = "fieldLabel";
const HEADING_ORDER = "headingOrder";

/** The ids of the rules of axe-core by the ids of their checks, which drop the dashes of a CND name. */
export const axeIdsByCheckId = (ruleIds: readonly string[]): ReadonlyMap<string, string> =>
  new Map(
    ruleIds.map((ruleId) => [
      ruleId === "label" ? FIELD_LABEL.toLowerCase() : ruleId.replaceAll("-", ""),
      ruleId,
    ]),
  );

const RUNNERS: Record<
  string,
  (group: ForeignCheckGroup, page: Page) => ForeignIssue[] | Promise<ForeignIssue[]>
> = {
  "contentgovernance:wcagA": runAxe,
  "contentgovernance:wcagAA": runAxe,
  "contentgovernance:a11yBestPractices": runAxe,
  "contentgovernance:seoBestPractices": runAxe,
  "contentgovernance:writingBestPractices": runAxe,
  "contentgovernance:ecodesign": runEcodesign,
};

export const languageOf = (url: string) => /\/render\/[^/]+\/([^/]+)\//.exec(url)?.[1] ?? "";

export async function runForeignGroups(
  url: string,
  groups: readonly ForeignCheckGroup[],
  mainResourceUuid: string,
  language: string,
  nodes?: Nodes,
  signal: AbortSignal = new AbortController().signal,
): Promise<ForeignOutcome> {
  let issues: ForeignIssue[] = [];
  const ranGroupUuids: string[] = [];
  const failedGroupUuids: string[] = [];
  const frame = document.createElement("iframe");
  frame.setAttribute("aria-hidden", "true");
  frame.tabIndex = -1;
  frame.style.cssText =
    "position:fixed;left:-10000px;top:0;width:1280px;height:900px;border:0;pointer-events:none";
  try {
    const win = await load(frame, url, signal);
    const page: Page = {
      win,
      doc: win.document,
      url,
      language,
      nodeUuid: mainResourceUuid,
    };
    for (const group of groups) {
      try {
        const run = RUNNERS[group.nodeType];
        if (!run) {
          throw new Error(`No foreign runner for ${group.nodeType}`);
        }
        issues.push(...firstIssues(await Promise.race([aborted(signal), run(group, page)])));
        ranGroupUuids.push(group.uuid);
      } catch (error) {
        console.warn(`Content governance: foreign group ${group.uuid} could not run`, error);
        failedGroupUuids.push(group.uuid);
      }
    }
    if (nodes) {
      try {
        issues = await findNodes(issues, nodes.editFrameUrl, nodes.uuids, signal);
      } catch (error) {
        console.warn("Content governance: the issues stay on the main resource", error);
      }
    }
  } catch (error) {
    console.warn(
      "Content governance: the page could not be rendered for the foreign groups",
      error,
    );
    return { issues: [], ranGroupUuids: [], failedGroupUuids: groups.map((group) => group.uuid) };
  } finally {
    frame.remove();
  }
  return {
    issues: issues.map(({ groupUuid, checkId, nodeUuid, locator, data }) => ({
      groupUuid,
      checkId,
      nodeUuid,
      ...(locator ? { locator } : {}),
      data,
    })),
    ranGroupUuids,
    failedGroupUuids,
  };
}

export function firstIssues<T extends { checkId: string }>(issues: readonly T[]): T[] {
  const counts = new Map<string, number>();
  return issues.filter((issue) => {
    const count = (counts.get(issue.checkId) ?? 0) + 1;
    counts.set(issue.checkId, count);
    return count <= MAX_PER_CHECK;
  });
}

const aborted = (signal: AbortSignal) =>
  new Promise<never>((_, reject) => {
    if (signal.aborted) {
      reject(signal.reason);
    }
    signal.addEventListener("abort", () => reject(signal.reason), { once: true });
  });

function load(frame: HTMLIFrameElement, url: string, signal: AbortSignal): Promise<AxeWindow> {
  const loaded = new Promise<AxeWindow>((resolve, reject) => {
    frame.addEventListener("load", () => {
      try {
        // A frame redirected to another origin, such as a login page, throws here.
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
      } catch (error) {
        reject(error);
      }
    });
    frame.src = url;
    document.body.append(frame);
    // A page of the same origin reuses the window of the initial about:blank, so it keeps this buffer.
    frame.contentWindow?.performance.setResourceTimingBufferSize(RESOURCE_BUFFER);
  });
  const limit = AbortSignal.any([signal, AbortSignal.timeout(LOAD_TIMEOUT)]);
  return Promise.race([aborted(limit), loaded]);
}

async function runAxe(group: ForeignCheckGroup, page: Page): Promise<ForeignIssue[]> {
  const checkIds = enabledChecks(group);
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
  const axeIds = axeIdsByCheckId(win.axe.getRules().map(({ ruleId }) => ruleId));
  const checkIdOf = new Map(
    checkIds.flatMap((checkId) => {
      const axeId = axeIds.get(checkId.toLowerCase());
      return axeId ? [[axeId, checkId] as const] : [];
    }),
  );
  const results = await win.axe.run(win.document, {
    runOnly: { type: "rule", values: [...checkIdOf.keys()] },
    resultTypes: ["violations"],
    iframes: false,
  });
  return results.violations.flatMap((violation) => {
    const checkId = checkIdOf.get(violation.id);
    return checkId
      ? violation.nodes.map((node) => {
          const element = elementOf(page.doc, node.target[0]);
          // In a shadow tree, the element is the host: the markup of axe is the one of the element.
          const html = element && typeof node.target[0] === "string" ? markup(element) : node.html;
          const previous = checkId === HEADING_ORDER ? previousHeading(page.doc, node) : null;
          return {
            groupUuid: group.uuid,
            checkId,
            nodeUuid: page.nodeUuid,
            locator: [{ key: "selector", value: clip(node.target.flat().join(" ")) }],
            data: [
              { key: "html", value: clip(html) },
              ...(previous ? [{ key: "previous", value: clip(markup(previous)) }] : []),
            ],
            element: element ?? undefined,
          };
        })
      : [];
  });
}

// axe relates an issue of heading-order to the heading before it, among the headings that it reads.
const previousHeading = (doc: Document, node: NodeResult) =>
  elementOf(doc, node.any.flatMap((check) => check.relatedNodes ?? [])[0]?.target[0]);

// axe names an element of a shadow tree by the selectors from its host down: it resolves to the host.
function elementOf(doc: Document, target: string | string[] | undefined): Element | null {
  const selector = Array.isArray(target) ? target[0] : target;
  try {
    return selector ? doc.querySelector(selector) : null;
  } catch {
    return null;
  }
}
