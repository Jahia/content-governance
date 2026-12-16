import {
  ApolloClient,
  ApolloLink,
  ApolloProvider,
  InMemoryCache,
  Observable,
} from "@apollo/client";
import { type ComponentProps, createElement } from "react";
import { createRoot } from "react-dom/client";
import { afterEach, describe, expect, it } from "vitest";
import { useSiteIssues } from "./SitePage.tsx";

afterEach(() => document.body.replaceChildren());

const TITLES: Record<string, { title: string; delay: number }> = {
  en: { title: "Old read", delay: 200 },
  fr: { title: "New read", delay: 0 },
};

const link = new ApolloLink(
  (operation) =>
    new Observable((observer) => {
      const { title, delay } = TITLES[(operation.variables as { language: string }).language];
      const timer = setTimeout(() => {
        observer.next({
          data: {
            jcr: {
              __typename: "JCRQuery",
              nodeByPath: {
                __typename: "JCRSite",
                uuid: "site",
                workspace: "EDIT",
                displayName: title,
              },
            },
            contentGovernance: {
              __typename: "ContentGovernanceQuery",
              groups: [],
              groupRoots: [],
              site: {
                __typename: "ContentGovernanceMainResource",
                uuid: "site",
                path: "/sites/digitall",
                lastAudit: null,
                running: [],
                issues: [],
              },
            },
          },
        });
        observer.complete();
      }, delay);
      return () => clearTimeout(timer);
    }),
);

function Title({ language }: { language: string }) {
  const { data, error } = useSiteIssues("digitall", language, "SITE");
  return createElement("p", null, data?.title ?? error ?? "");
}

describe("useSiteIssues", () => {
  it("keeps the newest read when an older read answers after it", async () => {
    const client = new ApolloClient({ link, cache: new InMemoryCache() });
    const host = document.body.appendChild(document.createElement("div"));
    const root = createRoot(host);
    const tree = (language: string) =>
      createElement(
        ApolloProvider,
        { client } as ComponentProps<typeof ApolloProvider>,
        createElement(Title, { language }),
      );
    root.render(tree("en"));
    await new Promise((resolve) => setTimeout(resolve, 20));
    root.render(tree("fr"));

    await expect.poll(() => host.textContent).toBe("New read");
    await new Promise((resolve) => setTimeout(resolve, 300));
    expect(host.textContent).toBe("New read");
  });
});
