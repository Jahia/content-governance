import { describe, expect, it } from "vitest";
import { latestStamps } from "./auditState.ts";
import type { Stamp } from "./model.ts";

const stamp = (origin: string, timestamp: string): Stamp => ({
  origin,
  auditId: `${origin}-${timestamp}`,
  user: "root",
  timestamp,
});

describe("latestStamps", () => {
  it("reads the latest stamp of an origin, not an older one that holds a failed group", () => {
    const audits = [
      stamp("SERVER", "2026-12-01T10:00:00Z"),
      stamp("SERVER", "2026-12-10T10:00:00Z"),
    ];
    expect(latestStamps(audits).map((s) => s.timestamp)).toEqual(["2026-12-10T10:00:00Z"]);
  });

  it("puts the latest origin first", () => {
    const audits = [
      stamp("SERVER", "2026-12-10T10:00:00Z"),
      stamp("FOREIGN", "2026-12-10T10:05:00Z"),
    ];
    expect(latestStamps(audits).map((s) => s.origin)).toEqual(["FOREIGN", "SERVER"]);
  });
});
