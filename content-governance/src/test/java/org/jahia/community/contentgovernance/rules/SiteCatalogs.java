package org.jahia.community.contentgovernance.rules;

import org.mockito.MockedStatic;

import java.nio.file.Path;
import java.util.List;

import static org.mockito.Mockito.mockStatic;

/**
 * The catalog of a site, for the tests of the packages that read the rules of a site through a mocked repository:
 * the rule nodes that the query of {@link ContentRules} would find, and the rules that another module ships.
 */
public final class SiteCatalogs {

    private SiteCatalogs() {
    }

    /**
     * Reads the rules of every site as if no site and no tree had a rule node: the query of the rule nodes needs the
     * query result of Jahia, which Mockito cannot build without Solr. Every other method of {@link ContentRules} runs.
     *
     * @return the static mock, to close at the end of the test
     */
    public static MockedStatic<ContentRules> withoutRuleNodes() {
        return mockStatic(ContentRules.class, invocation -> "nodes".equals(invocation.getMethod().getName())
                ? List.of() : invocation.callRealMethod());
    }

    /**
     * Starts a module that ships the rules of a folder, as its bundle would, until the result is closed.
     *
     * @param module the id of the module, which a site installs to see its rules
     * @param folder the folder of the rule files, with {@code subdomains/} and {@code domains/} for its own
     * @return what stops the module
     */
    public static AutoCloseable ship(String module, Path folder) {
        ShippedRules.put(ShippedRules.load(module, folder));
        return () -> ShippedRules.remove(module);
    }
}
