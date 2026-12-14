/// <reference types="vite/client" />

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
