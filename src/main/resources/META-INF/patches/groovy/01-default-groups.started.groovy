import org.jahia.services.content.JCRCallback
import org.jahia.services.content.JCRNodeWrapper
import org.jahia.services.content.JCRSessionWrapper
import org.jahia.services.content.JCRTemplate

def domains = [
        [name: "writing", en: "Writing", fr: "Rédaction", groups: [
                [name: "readability", type: "readability", en: "Readability", fr: "Lisibilité"],
                [name: "writing-best-practices", type: "writingBestPractices", en: "Writing best practices", fr: "Bonnes pratiques de rédaction"],
                [name: "translations", type: "translations", en: "Translations", fr: "Traductions"]]],
        [name: "seo-geo", en: "SEO & GEO", fr: "SEO et GEO", groups: [
                [name: "seo", type: "seo", en: "SEO metadata and tags", fr: "Métadonnées et balises SEO"],
                [name: "seo-best-practices", type: "seoBestPractices", en: "SEO best practices", fr: "Bonnes pratiques SEO"]]],
        [name: "accessibility", en: "Accessibility", fr: "Accessibilité", groups: [
                [name: "wcag-a", type: "wcagA", en: "WCAG A", fr: "WCAG A"],
                [name: "wcag-aa", type: "wcagAA", en: "WCAG AA", fr: "WCAG AA"],
                [name: "a11y-best-practices", type: "a11yBestPractices", en: "Accessibility best practices", fr: "Bonnes pratiques d'accessibilité"]]],
        [name: "performance", en: "Performance", fr: "Performance", groups: [
                [name: "links", type: "links", en: "Links", fr: "Liens"],
                [name: "ecodesign", type: "ecodesign", en: "Ecodesign", fr: "Écoconception"]]]]

def siteGroups = [
        [name: "site", type: "site", en: "Sitemap and AI search", fr: "Plan du site et recherche IA"]]

def child = { JCRNodeWrapper parent, String name, String type, String en, String fr ->
    if (parent.hasNode(name)) {
        return parent.getNode(name)
    }
    JCRNodeWrapper node = parent.addNode(name, type)
    node.getOrCreateI18N(Locale.ENGLISH).setProperty("jcr:title", en)
    node.getOrCreateI18N(Locale.FRENCH).setProperty("jcr:title", fr)
    log.info("Created {}", node.getPath())
    return node
}

JCRTemplate.getInstance().doExecuteWithSystemSession({ JCRSessionWrapper session ->
    JCRNodeWrapper contents = session.getNode("/sites/systemsite/contents")
    JCRNodeWrapper root = child(contents, "content-governance", "contentgovernance:root", "Content governance",
            "Gouvernance du contenu")
    JCRNodeWrapper pageRoot = child(root, "page-level", "contentgovernance:pageRoot", "Page-level checks",
            "Vérifications des pages")
    domains.each { domain ->
        JCRNodeWrapper parent = child(pageRoot, domain.name, "contentgovernance:domain", domain.en, domain.fr)
        domain.groups.each { group ->
            child(parent, group.name, "contentgovernance:" + group.type, group.en, group.fr)
        }
    }
    JCRNodeWrapper siteRoot = child(root, "site-level", "contentgovernance:siteRoot", "Site-level checks",
            "Vérifications du site")
    siteGroups.each { group ->
        child(siteRoot, group.name, "contentgovernance:" + group.type, group.en, group.fr)
    }
    session.save()
    return null
} as JCRCallback)
