import {
  type ComponentType,
  lazy,
  Suspense,
  useEffect,
  useState,
  useSyncExternalStore,
} from "react";
import { createPortal } from "react-dom";
import { MODULE } from "../i18n.ts";
import { IS_MAIN_RESOURCE_QUERY } from "./panel.gql.ts";

const Panel = lazy(() => import("./Panel.tsx"));

type State = ReturnType<NonNullable<NonNullable<typeof jahia>["reduxStore"]>["getState"]>;

const noSubscription = () => () => {};

function useRedux<T>(select: (state: State) => T): T | undefined {
  const store = globalThis.jahia?.reduxStore;
  return useSyncExternalStore(store?.subscribe ?? noSubscription, () =>
    store ? select(store.getState()) : undefined,
  );
}

type Props = {
  path?: string;
  language?: string;
  render: ComponentType<Record<string, unknown>>;
  [key: string]: unknown;
};

export function PanelAction({ path, language, render: Render, ...rest }: Props) {
  const jcontentPath = useRedux((state) => state.jcontent?.path);
  const reduxLanguage = useRedux((state) => state.language);
  const siteKey = useRedux((state) => state.site);
  const pagePath = path ?? jcontentPath;
  const contentLanguage = language ?? reduxLanguage;
  const client = globalThis.jahia?.apolloClient;
  const [mainResource, setMainResource] = useState<{ path: string; shows: boolean }>();
  const [open, setOpen] = useState(false);

  useEffect(() => {
    if (!client || !pagePath) {
      return;
    }
    client.query({ query: IS_MAIN_RESOURCE_QUERY, variables: { path: pagePath } }).then(
      ({ data }) => {
        const node = data.jcr.nodeByPath;
        const modules = node?.site?.installedModulesWithAllDependencies ?? [];
        setMainResource({
          path: pagePath,
          shows: Boolean(node?.isNodeType) && modules.includes(MODULE),
        });
      },
      () => setMainResource({ path: pagePath, shows: false }),
    );
  }, [client, pagePath]);

  if (
    !client ||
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
          <Suspense fallback={null}>
            <Panel
              key={`${pagePath}/${contentLanguage}`}
              client={client}
              siteKey={siteKey}
              path={pagePath}
              language={contentLanguage}
              onClose={() => setOpen(false)}
            />
          </Suspense>,
          document.body,
        )}
    </>
  );
}
