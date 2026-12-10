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

declare module "*.module.css" {
  const classes: { readonly [key: string]: string };
  export default classes;
}
