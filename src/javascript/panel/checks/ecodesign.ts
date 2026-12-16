import {
  enabledChecks,
  type ForeignIssue,
  type ForeignCheckGroup,
  issue,
  markup,
  type Page,
  threshold,
} from "./page.ts";

const OVERSIZE = 2;
const MAX_PER_CHECK = 100;
const LEGACY_FORMATS: Record<string, string> = {
  jpg: "JPEG",
  jpeg: "JPEG",
  png: "PNG",
  gif: "GIF",
};
const FONT = /\.(woff2?|ttf|otf|eot)(\?|#|$)/i;
// The default size of the Resource Timing buffer: the browser drops the entries after it.
const RESOURCE_BUFFER = 250;
const MEASURED = ["pageWeight", "requests", "thirdParty", "heavyAssets", "webFonts"];

const sizeOf = (entry: PerformanceResourceTiming) =>
  entry.transferSize || entry.encodedBodySize || 0;

// Sizes are in KB of 1,024 bytes, the unit of their thresholds.
const kb = (bytes: number) => Math.round(bytes / 1024);

const hostOf = (url: string) => {
  try {
    return new URL(url).hostname;
  } catch {
    return "";
  }
};

const extensionOf = (url: string) => {
  try {
    return new URL(url).pathname.split(".").pop()?.toLowerCase() ?? "";
  } catch {
    return "";
  }
};

export function runEcodesign(group: ForeignCheckGroup, page: Page): ForeignIssue[] {
  const checks = new Set(enabledChecks(group));
  const { win, doc } = page;
  const navigation = win.performance.getEntriesByType("navigation") as PerformanceResourceTiming[];
  const resources = win.performance.getEntriesByType("resource") as PerformanceResourceTiming[];
  if (resources.length >= RESOURCE_BUFFER && MEASURED.some((checkId) => checks.has(checkId))) {
    throw new Error(
      `The page loads at least ${RESOURCE_BUFFER} resources, more than the browser counts`,
    );
  }
  const all = [...navigation, ...resources];
  const issues: ForeignIssue[] = [];
  const counts = new Map<string, number>();
  const add = (checkId: string, data: Record<string, string | number>, element?: Element) => {
    const count = counts.get(checkId) ?? 0;
    if (checks.has(checkId) && count < MAX_PER_CHECK) {
      counts.set(checkId, count + 1);
      issues.push(issue(group, checkId, page, data, element));
    }
  };
  // Every graded check of Ecodesign is a max.
  const past = (checkId: string, value: number) =>
    checks.has(checkId) && value > threshold(group, checkId);
  const weight = kb(all.reduce((sum, entry) => sum + sizeOf(entry), 0));
  if (past("pageWeight", weight)) {
    add("pageWeight", { value: weight });
  }
  if (past("requests", all.length)) {
    add("requests", { value: all.length });
  }
  const pageHost = win.location.hostname;
  const thirdParty = [...new Set(resources.map((entry) => hostOf(entry.name)))].filter(
    (host) => host && host !== pageHost,
  );
  if (past("thirdParty", thirdParty.length)) {
    add("thirdParty", { value: thirdParty.length, names: thirdParty.join(", ") });
  }
  const elements = doc.getElementsByTagName("*").length;
  if (past("domSize", elements)) {
    add("domSize", { value: elements });
  }
  for (const entry of resources) {
    if (
      ["script", "link", "css"].includes(entry.initiatorType) &&
      !FONT.test(entry.name) &&
      past("heavyAssets", kb(sizeOf(entry)))
    ) {
      add("heavyAssets", { url: entry.name, value: kb(sizeOf(entry)) });
    }
  }
  const fonts = resources.filter((entry) => FONT.test(entry.name)).length;
  if (past("webFonts", fonts)) {
    add("webFonts", { value: fonts });
  }
  for (const media of doc.querySelectorAll(
    "video[autoplay], audio[autoplay], iframe[src*='autoplay=1']",
  )) {
    add("autoplay", { html: markup(media) }, media);
  }
  for (const image of doc.querySelectorAll("img")) {
    const url = image.currentSrc || image.src;
    if (!url) {
      continue;
    }
    if (!image.hasAttribute("width") || !image.hasAttribute("height")) {
      add("imageDimensions", { url }, image);
    }
    if (image.getBoundingClientRect().top > win.innerHeight && image.loading !== "lazy") {
      add("lazyLoading", { url }, image);
    }
    if (
      image.naturalWidth > 0 &&
      image.clientWidth > 0 &&
      image.naturalWidth > OVERSIZE * image.clientWidth
    ) {
      add(
        "oversizedImages",
        {
          url,
          natural: `${image.naturalWidth}×${image.naturalHeight}`,
          displayed: `${image.clientWidth}×${image.clientHeight}`,
        },
        image,
      );
    }
    const format = LEGACY_FORMATS[extensionOf(url)];
    if (format) {
      add("imageFormats", { url, format }, image);
    }
  }
  return issues;
}
