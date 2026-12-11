import { Report } from "@jahia/moonstone";
import { registry } from "@jahia/ui-extender";
import { lazy, Suspense } from "react";
import { i18n, MODULE, NAMESPACE } from "./i18n.ts";
import { PanelAction } from "./panel/PanelAction.tsx";

const PageOverview = lazy(() => import("./issues/PageOverview.tsx"));
const SiteAudit = lazy(() => import("./issues/SiteAudit.tsx"));

const sitePage = (Page: typeof PageOverview) => () => {
  const state = globalThis.jahia?.reduxStore?.getState();
  const siteKey = state?.site ?? "";
  const language = state?.language ?? "";
  return (
    <Suspense fallback={null}>
      <Page key={`${siteKey}/${language}`} siteKey={siteKey} language={language} />
    </Suspense>
  );
};

export default function () {
  registry.add("callback", "content-governance", {
    targets: ["jahiaApp-init:50"],
    callback: () => {
      i18n.loadNamespaces(NAMESPACE);
      registry.add("action", "contentGovernancePanel", {
        targets: ["headerPrimaryActions:890"],
        buttonIcon: <Report />,
        buttonLabel: `${NAMESPACE}:panel.action`,
        component: PanelAction,
      });
      registry.add("adminRoute", "contentGovernance", {
        targets: ["jcontent:70"],
        icon: <Report />,
        label: `${NAMESPACE}:issues.nav`,
        isSelectable: false,
        requireModuleInstalledOnSite: MODULE,
      });
      registry.add("adminRoute", "contentGovernance/pages", {
        targets: ["jcontent-contentGovernance:10"],
        label: `${NAMESPACE}:issues.pageOverview`,
        isSelectable: true,
        requireModuleInstalledOnSite: MODULE,
        render: sitePage(PageOverview),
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
