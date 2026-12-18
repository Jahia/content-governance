import { toIconComponentFunction } from "@jahia/moonstone";
import { registry } from "@jahia/ui-extender";
import { lazy, Suspense } from "react";
import { useSelector } from "react-redux";
import { ErrorBoundary, ErrorNote } from "./ErrorBoundary.tsx";
import { i18n, MODULE, NAMESPACE } from "./i18n.ts";
import type { JahiaState } from "./jahiaState.ts";
import { PanelAction } from "./panel/PanelAction.tsx";

// A shield with a check mark, as in content-governance 1.
const GovernanceIcon = toIconComponentFunction(
  `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="24" height="24" fill="currentColor"><path d="M12 1 3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4zm-2 16-4-4 1.41-1.41L10 14.17l6.59-6.59L18 9l-8 8z"/></svg>`,
);

const Pages = lazy(() => import("./issues/Pages.tsx"));
const SiteAudit = lazy(() => import("./issues/SiteAudit.tsx"));

function SiteRoute({ Page }: { Page: typeof Pages }) {
  const siteKey = useSelector((state: JahiaState) => state.site) ?? "";
  const language = useSelector((state: JahiaState) => state.language) ?? "";
  return (
    <ErrorBoundary key={`${siteKey}/${language}`} fallback={(error) => <ErrorNote error={error} />}>
      <Suspense fallback={null}>
        <Page siteKey={siteKey} language={language} />
      </Suspense>
    </ErrorBoundary>
  );
}

const sitePage = (Page: typeof Pages) => () => <SiteRoute Page={Page} />;

export default function () {
  registry.add("callback", "content-governance", {
    targets: ["jahiaApp-init:50"],
    callback: () => {
      i18n.loadNamespaces(NAMESPACE);
      registry.add("action", "contentGovernancePanel", {
        targets: ["headerPrimaryActions:890"],
        buttonIcon: <GovernanceIcon />,
        buttonLabel: `${NAMESPACE}:panel.action`,
        component: PanelAction,
      });
      registry.add("adminRoute", "contentGovernance", {
        targets: ["jcontent:70"],
        icon: <GovernanceIcon />,
        label: `${NAMESPACE}:issues.nav`,
        isSelectable: false,
        requireModuleInstalledOnSite: MODULE,
      });
      registry.add("adminRoute", "contentGovernance/pages", {
        targets: ["jcontent-contentGovernance:10"],
        label: `${NAMESPACE}:issues.pages`,
        isSelectable: true,
        requireModuleInstalledOnSite: MODULE,
        render: sitePage(Pages),
      });
      registry.add("adminRoute", "contentGovernance/site", {
        targets: ["jcontent-contentGovernance:20"],
        label: `${NAMESPACE}:issues.siteAudit`,
        isSelectable: true,
        requireModuleInstalledOnSite: MODULE,
        render: sitePage(SiteAudit),
      });
    },
  });
}
