import { Report } from "@jahia/moonstone";
import { registry } from "@jahia/ui-extender";
import { lazy, Suspense } from "react";
import { i18n, NAMESPACE } from "./i18n.ts";
import { PanelAction } from "./panel/PanelAction.tsx";

const IssuesApp = lazy(() => import("./issues/IssuesApp.tsx"));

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
      registry.add("adminRoute", "contentGovernanceIssues", {
        targets: ["jcontent:70"],
        icon: <Report />,
        label: `${NAMESPACE}:issues.nav`,
        isSelectable: true,
        render: () => {
          const state = globalThis.jahia?.reduxStore?.getState();
          const siteKey = state?.site ?? "";
          const language = state?.language ?? "";
          return (
            <Suspense fallback={null}>
              <IssuesApp key={`${siteKey}/${language}`} siteKey={siteKey} language={language} />
            </Suspense>
          );
        },
      });
    },
  });
}
