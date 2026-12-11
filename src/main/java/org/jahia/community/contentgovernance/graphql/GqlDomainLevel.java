package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import javax.jcr.RepositoryException;

@GraphQLName("ContentGovernanceDomainLevel")
@GraphQLDescription("One folder of the path of a domain")
public class GqlDomainLevel {

    private final String name;
    private final String path;
    private final Domains domains;

    GqlDomainLevel(String name, String path, Domains domains) {
        this.name = name;
        this.path = path;
        this.domains = domains;
    }

    @GraphQLField
    @GraphQLName("name")
    @GraphQLNonNull
    public String getName() {
        return name;
    }

    @GraphQLField
    @GraphQLName("path")
    @GraphQLNonNull
    @GraphQLDescription("The path of the folder from contents/content-governance")
    public String getPath() {
        return path;
    }

    @GraphQLField
    @GraphQLName("rank")
    @GraphQLDescription("The position of the folder among the folders of its parent, in the order of the system site,"
            + " then of the site; null when the level is not a content folder")
    public Integer getRank() {
        try {
            Domains.Folder folder = domains.folder(path);
            return folder == null ? null : folder.rank();
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    @GraphQLField
    @GraphQLName("title")
    @GraphQLNonNull
    @GraphQLDescription("The jcr:title of the folder in the language of the reader, then in English, then its name;"
            + " the system site is read first, then the site")
    public String getTitle(
            @GraphQLName("interfaceLanguage") @GraphQLDescription("The language of the reader;" + " English by default")
                    String interfaceLanguage) {
        try {
            return Domains.title(domains.folder(path), name, Access.interfaceLocale(interfaceLanguage));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }
}
