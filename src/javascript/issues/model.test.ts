import { describe, expect, it } from "vitest";
import { toCounts, totalCounts } from "./model.ts";

describe("toCounts", () => {
  it("keys the counts of the API by domain and adds them up", () => {
    const counts = toCounts([
      { domain: "seo", major: 2, minor: 1 },
      null,
      { domain: "", major: 0, minor: 4 },
    ]);

    expect(Object.fromEntries(counts)).toEqual({
      "seo": { major: 2, minor: 1 },
      "": { major: 0, minor: 4 },
    });
    expect(totalCounts(counts)).toEqual({ major: 2, minor: 5 });
    expect(totalCounts(new Map())).toEqual({ major: 0, minor: 0 });
  });
});
