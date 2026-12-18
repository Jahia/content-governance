import {
  ApolloClient,
  ApolloLink,
  ApolloProvider,
  InMemoryCache,
  Observable,
} from "@apollo/client";
import { type ComponentProps, createElement } from "react";
import { createRoot } from "react-dom/client";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it } from "vitest";
import { PanelAction } from "./PanelAction.tsx";

afterEach(() => document.body.replaceChildren());

const DELAYS: Record<string, number> = { "/sites/digitall/old": 200, "/sites/digitall/new": 0 };

const link = new ApolloLink(
  (operation) =>
    new Observable((observer) => {
      const { path } = operation.variables as { path: string };
      const timer = setTimeout(() => {
        observer.next({
          data: {
            jcr: {
              nodeByPath: {
                uuid: path,
                workspace: "EDIT",
                isNodeType: true,
                site: {
                  uuid: "site",
                  workspace: "EDIT",
                  installedModulesWithAllDependencies: ["content-governance"],
                },
              },
            },
          },
        });
        observer.complete();
      }, DELAYS[path]);
      return () => clearTimeout(timer);
    }),
);

const store = {
  getState: () => ({ site: "digitall", language: "en" }),
  subscribe: () => () => {},
  dispatch: (action: unknown) => action,
};

const Render = ({ onClick }: { onClick?: () => void }) =>
  createElement("button", { onClick }, "Content governance");

const tree = (path: string, client: ApolloClient<object>) =>
  createElement(
    Provider,
    { store } as unknown as ComponentProps<typeof Provider>,
    createElement(
      ApolloProvider,
      { client } as ComponentProps<typeof ApolloProvider>,
      createElement(PanelAction, { path, language: "en", render: Render as never }),
    ),
  );

describe("PanelAction", () => {
  it("keeps the button of the current page when the reply for the previous page comes late", async () => {
    const client = new ApolloClient({ link, cache: new InMemoryCache({ addTypename: false }) });
    const host = document.body.appendChild(document.createElement("div"));
    const root = createRoot(host);
    root.render(tree("/sites/digitall/old", client));
    await new Promise((resolve) => setTimeout(resolve, 20));
    root.render(tree("/sites/digitall/new", client));

    await expect.poll(() => host.querySelector("button")).not.toBeNull();
    await new Promise((resolve) => setTimeout(resolve, 300));
    expect(host.querySelector("button")).not.toBeNull();
  });
});
