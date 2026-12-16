import { Typography } from "@jahia/moonstone";
import { Component, type ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "./i18n.ts";

type Props = { children: ReactNode; fallback?: (error: Error) => ReactNode };

export class ErrorBoundary extends Component<Props, { error: Error | null }> {
  override state: { error: Error | null } = { error: null };

  static getDerivedStateFromError(error: Error) {
    return { error };
  }

  override componentDidCatch(error: Error) {
    console.error("Content governance: a view failed", error);
  }

  override render() {
    const { error } = this.state;
    if (error === null) {
      return this.props.children;
    }
    return this.props.fallback?.(error) ?? null;
  }
}

export function ErrorNote({ error }: { error: Error }) {
  const { t } = useTranslation(NAMESPACE);
  return <Typography role="alert">{t("issues.crashed", { error: error.message })}</Typography>;
}
