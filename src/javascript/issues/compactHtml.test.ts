import { describe, expect, it } from "vitest";
import { collapseSpace, compactHtml } from "./compactHtml.ts";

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

  it("keeps a self-closing tag and a tag cut by the size limit", () => {
    expect(compactHtml('<img src="x.png" alt="" />')).toBe("<img/>");
    expect(compactHtml('<table align="center" border="1">')).toBe("<table>");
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
