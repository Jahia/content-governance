import { useApolloClient } from "@apollo/client";
import { type ComponentType, lazy, Suspense, useEffect, useState } from "react";
import { createPortal } from "react-dom";
import { useSelector } from "react-redux";
import { ErrorBoundary } from "../ErrorBoundary.tsx";
import { MODULE } from "../i18n.ts";
import type { JahiaState } from "../jahiaState.ts";
import { IS_MAIN_RESOURCE_QUERY } from "./panel.gql.ts";

const Panel = lazy(() => import("./Panel.tsx"));

type Props = {
  path?: string;
  language?: string;
  render: ComponentType<Record<string, unknown>>;
  [key: string]: unknown;
};

export function PanelAction({ path, language, render: Render, ...rest }: Props) {
  const jcontentPath = useSelector((state: JahiaState) => state.jcontent?.path);
  const reduxLanguage = useSelector((state: JahiaState) => state.language);
  const siteKey = useSelector((state: JahiaState) => state.site);
  const pagePath = path ?? jcontentPath;
  const contentLanguage = language ?? reduxLanguage;
  const client = useApolloClient();
  const [mainResource, setMainResource] = useState<{ path: string; shows: boolean }>();
  const [open, setOpen] = useState(false);

  useEffect(() => {
    if (!pagePath) {
      return;
    }
    let live = true;
    client.query({ query: IS_MAIN_RESOURCE_QUERY, variables: { path: pagePath } }).then(
      ({ data }) => {
        const node = data.jcr.nodeByPath;
        const modules = node?.site?.installedModulesWithAllDependencies ?? [];
        if (live) {
          setMainResource({
            path: pagePath,
            shows: Boolean(node?.isNodeType) && modules.includes(MODULE),
          });
        }
      },
      () => live && setMainResource({ path: pagePath, shows: false }),
    );
    return () => {
      live = false;
    };
  }, [client, pagePath]);

  if (
    !pagePath ||
    !contentLanguage ||
    !siteKey ||
    mainResource?.path !== pagePath ||
    !mainResource.shows
  ) {
    return null;
  }
  return (
    <>
      <Render {...rest} onClick={() => setOpen((isOpen) => !isOpen)} />
      {open &&
        createPortal(
          <ErrorBoundary key={`${pagePath}/${contentLanguage}`}>
            <Suspense fallback={null}>
              <Panel
                client={client}
                siteKey={siteKey}
                path={pagePath}
                language={contentLanguage}
                onClose={() => setOpen(false)}
              />
            </Suspense>
          </ErrorBoundary>,
          document.body,
        )}
    </>
  );
}
