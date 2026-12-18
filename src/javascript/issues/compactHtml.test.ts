import { describe, expect, it } from "vitest";
import { collapseSpace } from "./compactHtml.ts";

describe("collapseSpace", () => {
  it("keeps one space between words and between inline elements", () => {
    expect(collapseSpace("<p>Read\n\t the  <b>terms</b>  now </p>")).toBe(
      "<p>Read the <b>terms</b> now</p>",
    );
    expect(collapseSpace("<ul> <li>a</li> <li>b</li> </ul>")).toBe(
      "<ul><li>a</li> <li>b</li></ul>",
    );
  });
});
