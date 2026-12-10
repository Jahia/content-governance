/// <reference types="vite/client" />

declare var jahia:
  | {
      apolloClient?: import("@apollo/client").ApolloClient<
        import("@apollo/client").NormalizedCacheObject
      >;
      reduxStore?: {
        getState: () => { site?: string; language?: string; jcontent?: { path?: string } };
        subscribe: (listener: () => void) => () => void;
      };
    }
  | undefined;

/** The Content Editor API of jContent. */
declare var CE_API:
  | {
      edit: (options: {
        uuid: string;
        site: string;
        lang: string;
        isFullscreen?: boolean;
        onClosedCallback?: () => void;
      }) => void;
    }
  | undefined;

declare module "*.module.css" {
  const classes: { readonly [key: string]: string };
  export default classes;
}
