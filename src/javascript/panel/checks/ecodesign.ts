import {
  enabledChecks,
  type ForeignIssue,
  type ForeignCheckGroup,
  issue,
  markup,
  type Page,
  setting,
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

const sizeOf = (entry: PerformanceResourceTiming) =>
  entry.transferSize || entry.encodedBodySize || 0;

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
  const totalBytes = all.reduce((sum, entry) => sum + sizeOf(entry), 0);
  if (totalBytes > setting(group, "maxBytes")) {
    add("pageWeight", { totalBytes, requests: all.length });
  }
  const maxRequests = setting(group, "maxRequests");
  if (all.length > maxRequests) {
    add("requests", { requests: all.length, max: maxRequests });
  }
  const pageHost = win.location.hostname;
  const thirdParty = [...new Set(resources.map((entry) => hostOf(entry.name)))].filter(
    (host) => host && host !== pageHost,
  );
  const maxHosts = setting(group, "maxThirdPartyHosts");
  if (thirdParty.length > maxHosts) {
    add("thirdParty", { hosts: thirdParty.length, max: maxHosts, names: thirdParty.join(", ") });
  }
  const elements = doc.getElementsByTagName("*").length;
  const maxElements = setting(group, "maxElements");
  if (elements > maxElements) {
    add("domSize", { elements, max: maxElements });
  }
  const maxAsset = setting(group, "maxAssetBytes");
  for (const entry of resources) {
    if (
      ["script", "link", "css"].includes(entry.initiatorType) &&
      !FONT.test(entry.name) &&
      sizeOf(entry) > maxAsset
    ) {
      add("heavyAssets", { url: entry.name, bytes: sizeOf(entry), max: maxAsset });
    }
  }
  const fonts = resources.filter((entry) => FONT.test(entry.name)).length;
  const maxFonts = setting(group, "maxFonts");
  if (fonts > maxFonts) {
    add("webFonts", { fonts, max: maxFonts });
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
