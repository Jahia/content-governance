package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import javax.jcr.AccessDeniedException;
import javax.jcr.PathNotFoundException;
import org.junit.jupiter.api.Test;

class GqlGroupRootTest {

    private static final GqlTarget.Nodes NONE = path -> {
        throw new AssertionError("read " + path);
    };

    @Test
    void theFolderOfTheSystemSiteComesBeforeTheFolderOfTheSite() {
        List<GqlGroupRoot> pages = GqlGroupRoot.of("digitall", GqlScope.MAIN_RESOURCE, NONE);
        List<GqlGroupRoot> site = GqlGroupRoot.of("digitall", GqlScope.SITE, NONE);

        assertEquals(
                List.of("systemsite", "digitall"),
                pages.stream().map(GqlGroupRoot::getSiteKey).toList());
        assertEquals(
                List.of(
                        "/sites/systemsite/contents/content-governance/page-level",
                        "/sites/digitall/contents/content-governance/page-level"),
                pages.stream().map(GqlGroupRoot::getPath).toList());
        assertEquals(
                List.of(
                        "/sites/systemsite/contents/content-governance/site-level",
                        "/sites/digitall/contents/content-governance/site-level"),
                site.stream().map(GqlGroupRoot::getPath).toList());
    }

    @Test
    void theSystemSiteHasOneFolder() {
        List<GqlGroupRoot> roots = GqlGroupRoot.of("systemsite", GqlScope.SITE, NONE);

        assertEquals(
                List.of("/sites/systemsite/contents/content-governance/site-level"),
                roots.stream().map(GqlGroupRoot::getPath).toList());
    }

    @Test
    void aFolderThatIsGoneOrThatTheReaderCannotReadHasNoNode() {
        GqlTarget.Nodes gone = path -> {
            throw new PathNotFoundException(path);
        };
        GqlTarget.Nodes denied = path -> {
            throw new AccessDeniedException(path);
        };

        assertNull(
                GqlGroupRoot.of("digitall", GqlScope.MAIN_RESOURCE, gone).get(0).getNode());
        assertNull(GqlGroupRoot.of("digitall", GqlScope.MAIN_RESOURCE, denied)
                .get(1)
                .getNode());
    }
}
