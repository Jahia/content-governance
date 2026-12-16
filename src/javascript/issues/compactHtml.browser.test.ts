import { describe, expect, it } from "vitest";
import { compactHtml } from "./compactHtml.ts";

describe("compactHtml", () => {
  it("drops the attributes of every opening tag", () => {
    expect(compactHtml('<a target="" href="/legal-terms.html">Legal terms</a>')).toBe(
      "<a>Legal terms</a>",
    );
  });

  it("keeps a > inside a quoted attribute out of the tag", () => {
    expect(compactHtml("<a title='a > b' href=x>Fees</a>")).toBe("<a>Fees</a>");
  });

  it("drops the comments between texts", () => {
    expect(compactHtml('<p class="x">3<!-- --> <!-- -->bedrooms</p>')).toBe("<p>3 bedrooms</p>");
  });

  it("writes the markup that the browser parses", () => {
    expect(compactHtml('<img src="x.png" alt="" />')).toBe("<img>");
    expect(compactHtml('<table align="center" border="1">')).toBe("<table></table>");
    expect(compactHtml("<p>Fees &amp; charges &lt; 5%</p>")).toBe(
      "<p>Fees &amp; charges &lt; 5%</p>",
    );
  });

  it("keeps the mark of a markup that the size limit cut", () => {
    expect(compactHtml('<p class="x">Read the terms of the agen…')).toBe(
      "<p>Read the terms of the agen…</p>",
    );
    expect(compactHtml('<p>Read the <a href="/fees.html" title="Luxe …')).toBe("<p>Read the</p>…");
    expect(compactHtml('<a href="/fees.html" title="Luxe …')).toBe(
      '<a href="/fees.html" title="Luxe …',
    );
  });

  it("reads the indented markup of axe on one line", () => {
    expect(compactHtml('<a href="/events.html">\n                    Upcoming</a>')).toBe(
      "<a>Upcoming</a>",
    );
    expect(compactHtml('<a class="navbar-brand" href="/">\n    <img src="logo.png">\n  </a>')).toBe(
      "<a><img></a>",
    );
    expect(compactHtml('<div\n  class="x"\n  id="y">ok</div>')).toBe("<div>ok</div>");
  });
});
