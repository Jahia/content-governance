import { describe, expect, it } from "vitest";
import { auditState, latestDate, latestStamps } from "./auditState.ts";
import type { Stamp } from "./model.ts";

const stamp = (origin: string, timestamp: string): Stamp => ({
  origin,
  auditId: `${origin}-${timestamp}`,
  user: "root",
  timestamp,
});

const at = (date: string) => Date.parse(date);

describe("auditState", () => {
  it("is not audited without a stamp, even before the date of change is read", () => {
    expect(auditState({ audits: [], running: [] }, undefined)).toBe("notAudited");
  });

  it("waits for the date of change of an audited main resource", () => {
    const audits = [stamp("SERVER", "2026-12-10T10:00:00Z")];
    expect(auditState({ audits, running: [] }, undefined)).toBeUndefined();
  });

  it("is relevant when nothing changed since the start of the oldest half", () => {
    const audits = [
      stamp("SERVER", "2026-12-10T10:00:00Z"),
      stamp("FOREIGN", "2026-12-10T10:00:01Z"),
    ];
    expect(auditState({ audits, running: [] }, at("2026-12-10T09:00:00Z"))).toBe("relevant");
  });

  it("is outdated when a change came after the start of one half", () => {
    const audits = [
      stamp("SERVER", "2026-12-10T12:00:00Z"),
      stamp("FOREIGN", "2026-12-10T10:00:00Z"),
    ];
    expect(auditState({ audits, running: [] }, at("2026-12-10T11:00:00Z"))).toBe("outdated");
  });

  it("reads the latest stamp of an origin, not an older one that holds a failed rule", () => {
    const audits = [
      stamp("SERVER", "2026-12-01T10:00:00Z"),
      stamp("SERVER", "2026-12-10T10:00:00Z"),
    ];
    expect(latestStamps(audits).map((s) => s.timestamp)).toEqual(["2026-12-10T10:00:00Z"]);
    expect(auditState({ audits, running: [] }, at("2026-12-05T00:00:00Z"))).toBe("relevant");
  });
});

describe("latestDate", () => {
  it("skips the missing and the invalid dates", () => {
    expect(latestDate([null, "not a date", "2026-12-10T10:00:00Z", undefined])).toBe(
      at("2026-12-10T10:00:00Z"),
    );
    expect(latestDate([null])).toBeUndefined();
  });
});
