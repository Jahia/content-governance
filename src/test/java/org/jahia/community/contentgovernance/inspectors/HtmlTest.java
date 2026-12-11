package org.jahia.community.contentgovernance.inspectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class HtmlTest {

    @Test
    void parsesTheHtmlOfARichText() {
        Html.Element root = Html.parse("<p class=x>Caf&eacute; <b>au</b><br>lait</p><p>Two &amp; <img src='a.png' alt>"
                + "<!-- note --></p><ul><li>One<li>Two</ul><script>var a = '<p>';</script>");
        assertEquals(2, root.find("p").size());
        assertEquals("Café au lait", root.find("p").get(0).text());
        assertEquals("", root.find("img").get(0).attr("alt"));
        assertEquals(2, root.find("li").size());
        assertEquals("<p class=\"x\">", root.find("p").get(0).opening());
    }

    @Test
    void splitsTheTextIntoBlocks() {
        Html.Element root = Html.parse("Intro<h2>Title</h2><p>One<br>line.</p><ul><li>Item</li></ul>");
        assertEquals(
                List.of(
                        new Html.Block("p", "Intro"),
                        new Html.Block("h2", "Title"),
                        new Html.Block("p", "One line."),
                        new Html.Block("li", "Item")),
                Html.blocks(root));
    }
}
