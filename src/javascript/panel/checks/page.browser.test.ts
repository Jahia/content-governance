import { describe, expect, it } from "vitest";
import { compactHtml } from "../../issues/compactHtml.ts";
import { MAX_LENGTH, markup } from "./page.ts";

const element = (html: string) => {
  const template = document.createElement("template");
  template.innerHTML = html;
  return template.content.firstElementChild as Element;
};

describe("markup", () => {
  it("cuts a long text at a word, and keeps the attributes of the start tag for the tooltip", () => {
    const heading = element(
      '<h3 class="lead">\n    Digitall is a global network of digital agencies with offices in 20 countries\n  </h3>',
    );
    expect(markup(heading)).toBe('<h3 class="lead">Digitall is a global network of digital…');
    expect(compactHtml(markup(heading))).toBe("<h3>Digitall is a global network of digital…</h3>");
  });

  it("keeps the children as tags without attributes, on one line", () => {
    const logo = element('<a href="/" class="brand">\n  <img src="/logo.png" alt="">\n</a>');
    expect(markup(logo)).toBe('<a href="/" class="brand"><img></a>');
    expect(compactHtml(markup(logo))).toBe("<a><img></a>");
    expect(markup(element('<input type="text" name="q">'))).toBe('<input type="text" name="q">');
  });

  it("cuts before a tag that the bound splits", () => {
    expect(
      compactHtml(
        markup(
          element(
            '<div><span>Fees</span><a href="#">Read more about the fees of the agency</a></div>',
          ),
        ),
      ),
    ).toBe("<div><span>Fees</span><a>Read more about the…</a></div>");
    expect(markup(element("<ul><li>One item of the list here</li><li>Two</li></ul>"))).toBe(
      "<ul><li>One item of the list here</li><li>Two…",
    );
  });

  it("drops the comments and the code of scripts and styles", () => {
    expect(markup(element("<p>3<!-- --> bedrooms<script>var x = 1;</script> &lt; 4</p>"))).toBe(
      "<p>3 bedrooms<script></script> &lt; 4</p>",
    );
  });

  it("bounds a start tag with long or many attributes", () => {
    const image = element(
      `<img src="data:image/png;base64,${"A".repeat(5000)}" ${Array.from(
        { length: 100 },
        (_, index) => `data-x${index}="${"v".repeat(50)}"`,
      ).join(" ")}>`,
    );
    const html = markup(image);
    expect(html.length).toBeLessThan(MAX_LENGTH);
    expect(html).toMatch(/^<img src="data:image\/png;base64,A+…" data-x0=/);
    expect(compactHtml(html)).toBe("<img>");
  });
});
