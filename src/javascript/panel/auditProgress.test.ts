import { describe, expect, it } from "vitest";
import { auditProgress } from "./auditProgress.ts";

const server = (auditId: string) => ({ origin: "SERVER", auditId });
const foreign = (auditId: string) => ({ origin: "FOREIGN", auditId });

describe("auditProgress", () => {
  it("runs while one half of the audit still runs, whichever ended first", () => {
    expect(
      auditProgress({ audits: [server("a")], running: [foreign("a")] }, "a", ["SERVER", "FOREIGN"]),
    ).toBe("running");
    expect(
      auditProgress({ audits: [foreign("a")], running: [server("a")] }, "a", ["SERVER", "FOREIGN"]),
    ).toBe("running");
  });

  it("is stored once every half that runs lists the audit id", () => {
    const row = { audits: [server("old"), server("a"), foreign("a")], running: [] };
    expect(auditProgress(row, "a", ["SERVER", "FOREIGN"])).toBe("stored");
    expect(auditProgress({ audits: [server("a")], running: [] }, "a", ["SERVER"])).toBe("stored");
  });

  it("is lost when a half no longer runs and never stored, such as after a newer audit", () => {
    const row = { audits: [server("a"), foreign("newer")], running: [server("newer")] };
    expect(auditProgress(row, "a", ["SERVER", "FOREIGN"])).toBe("lost");
  });

  it("ignores the running audits of another audit id", () => {
    const row = { audits: [server("a")], running: [server("other"), null] };
    expect(auditProgress(row, "a", ["SERVER"])).toBe("stored");
  });
});
