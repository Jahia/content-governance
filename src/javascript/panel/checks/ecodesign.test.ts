import { describe, expect, it } from "vitest";
import { runEcodesign } from "./ecodesign.ts";
import type { ForeignCheckGroup, ForeignIssue, Page } from "./page.ts";

const entry = (name: string, initiatorType: string, transferSize: number) =>
  ({
    name,
    initiatorType,
    transferSize,
    encodedBodySize: transferSize,
  }) as PerformanceResourceTiming;

function pageOf(resources: PerformanceResourceTiming[], elements: number): Page {
  const navigation = [entry("https://site.test/home.html", "navigation", 20_000)];
  const win = {
    performance: {
      getEntriesByType: (type: string) => (type === "navigation" ? navigation : resources),
    },
    location: { hostname: "site.test" },
    innerHeight: 800,
  } as unknown as Window;
  const doc = {
    getElementsByTagName: () => ({ length: elements }),
    querySelectorAll: () => [],
  } as unknown as Document;
  return { win, doc, url: "https://site.test/home.html", language: "en", nodeUuid: "home" };
}

const groupOf = (thresholds: Record<string, number>): ForeignCheckGroup => ({
  uuid: "eco",
  nodeType: "contentgovernance:ecodesign",
  checks: Object.entries(thresholds).map(([id, threshold]) => ({ id, threshold })),
  properties: [],
});

const dataOf = (issues: ForeignIssue[]) =>
  issues.map((issue) => [
    issue.checkId,
    Object.fromEntries(issue.data.map(({ key, value }) => [key, value])),
  ]);

const RESOURCES = [
  entry("https://site.test/app.js", "script", 61_000),
  entry("https://cdn.test/a.woff2", "css", 10_000),
  entry("https://site.test/b.woff2", "css", 10_000),
];

describe("runEcodesign", () => {
  it("reports each measure over the threshold that the server sent, with its value, a size in KB", () => {
    const group = groupOf({
      pageWeight: 99,
      requests: 3,
      thirdParty: 0,
      domSize: 9,
      heavyAssets: 50,
      webFonts: 1,
    });

    expect(dataOf(runEcodesign(group, pageOf(RESOURCES, 10)))).toEqual([
      ["requests", { value: "4" }],
      ["thirdParty", { value: "1", names: "cdn.test" }],
      ["domSize", { value: "10" }],
      ["heavyAssets", { url: "https://site.test/app.js", value: "60" }],
      ["webFonts", { value: "2" }],
    ]);
    expect(dataOf(runEcodesign(groupOf({ pageWeight: 98 }), pageOf(RESOURCES, 10)))).toEqual([
      ["pageWeight", { value: "99" }],
    ]);
  });

  it("fails its group when the browser stopped counting the resources, and still checks the images", () => {
    const many = Array.from({ length: 250 }, (_, index) =>
      entry(`https://site.test/${index}.png`, "img", 1000),
    );

    expect(() => runEcodesign(groupOf({ requests: 300 }), pageOf(many, 10))).toThrow(/250/);
    expect(runEcodesign(groupOf({ domSize: 100 }), pageOf(many, 10))).toEqual([]);
  });

  it("measures nothing for a check that is off, and needs no threshold for it", () => {
    expect(runEcodesign(groupOf({}), pageOf(RESOURCES, 5000))).toEqual([]);
  });
});
