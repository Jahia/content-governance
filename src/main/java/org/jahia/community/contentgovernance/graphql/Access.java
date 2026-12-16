package org.jahia.community.contentgovernance.graphql;

import java.util.Locale;
import java.util.regex.Pattern;
import javax.jcr.AccessDeniedException;
import javax.jcr.ItemNotFoundException;
import javax.jcr.PathNotFoundException;
import javax.jcr.RepositoryException;
import org.jahia.community.contentgovernance.core.AuditBusyException;
import org.jahia.community.contentgovernance.core.ForeignAuditRejectedException;
import org.jahia.modules.graphql.provider.dxm.DataFetchingException;
import org.jahia.osgi.BundleUtils;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionFactory;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.usermanager.JahiaUser;
import org.jahia.services.usermanager.JahiaUserManagerService;
import org.jahia.utils.LanguageCodeConverters;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class Access {

    static final String EDIT_PERMISSION = "jcr:write";
    static final Pattern SITE_KEY = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final String DENIED = "Permission denied or not found";
    private static final Logger logger = LoggerFactory.getLogger(Access.class);

    private Access() {}

    static JCRSessionWrapper session(String language) throws RepositoryException {
        requireUser();
        if (!isLanguageCode(language)) {
            throw new IllegalArgumentException("Invalid language");
        }
        return JCRSessionFactory.getInstance()
                .getCurrentUserSession("default", LanguageCodeConverters.languageCodeToLocale(language));
    }

    static Locale interfaceLocale(String interfaceLanguage) {
        if (interfaceLanguage == null) {
            return Locale.ENGLISH;
        }
        if (!isLanguageCode(interfaceLanguage)) {
            throw new IllegalArgumentException("Invalid interface language");
        }
        return LanguageCodeConverters.languageCodeToLocale(interfaceLanguage);
    }

    private static boolean isLanguageCode(String code) {
        return code != null && !code.isEmpty() && LanguageCodeConverters.isValidLanguageCode(code);
    }

    static void requireUser() throws AccessDeniedException {
        JahiaUser user = JCRSessionFactory.getInstance().getCurrentUser();
        if (user == null || JahiaUserManagerService.isGuest(user)) {
            throw new AccessDeniedException();
        }
    }

    static void requireEdit(JCRNodeWrapper node) throws AccessDeniedException {
        if (!node.hasPermission(EDIT_PERMISSION)) {
            throw new AccessDeniedException();
        }
    }

    static <T> T service(Class<T> type) {
        T service = BundleUtils.getOsgiService(type, null);
        if (service == null) {
            throw new DataFetchingException(type.getSimpleName() + " is not available: is an issue store installed?");
        }
        return service;
    }

    static DataFetchingException fail(Exception e) {
        if (e instanceof DataFetchingException dataFetchingException) {
            return dataFetchingException;
        }
        if (e instanceof AccessDeniedException
                || e instanceof PathNotFoundException
                || e instanceof ItemNotFoundException) {
            return new DataFetchingException(DENIED);
        }
        if (e instanceof IllegalArgumentException
                || e instanceof ForeignAuditRejectedException
                || e instanceof AuditBusyException) {
            return new DataFetchingException(e.getMessage());
        }
        logger.warn("Content governance request failed", e);
        return new DataFetchingException("The request failed: see the server log");
    }
}
