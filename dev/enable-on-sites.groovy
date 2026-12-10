import org.jahia.registries.ServicesRegistry

// The module installs itself on the system site; the demo sites enable it here, once.
def registry = ServicesRegistry.getInstance()
["digitall", "luxe"].each { key ->
    def site = registry.getJahiaSitesService().getSiteByKey(key)
    if (site == null) {
        log.warn("content-governance: no site ${key}")
    } else if (!site.getInstalledModules().contains("content-governance")) {
        registry.getJahiaTemplateManagerService().installModule("content-governance", site.getJCRLocalPath(), "root")
        log.info("content-governance: enabled on ${key}")
    }
}
