import { HandleResize } from "@jahia/moonstone";
import { type KeyboardEvent, type PointerEvent, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import styles from "./Panel.module.css";
import { maxDockedWidth } from "./useDock.ts";

const KEY = "content-governance.panelWidth";
const DEFAULT_WIDTH = 560;
const MIN_WIDTH = 360;
const STEP = 16;

const clamp = (width: number) => Math.round(Math.max(MIN_WIDTH, Math.min(width, maxDockedWidth())));

const read = () => {
  try {
    const value = Number(globalThis.localStorage?.getItem(KEY));
    return value >= MIN_WIDTH ? value : DEFAULT_WIDTH;
  } catch {
    return DEFAULT_WIDTH;
  }
};

/** The width that the contributor gave the panel last, kept in the browser. */
export function useStoredWidth(): [number, (width: number) => void] {
  const [width, setWidth] = useState(read);
  return [
    width,
    (next) => {
      setWidth(next);
      try {
        globalThis.localStorage?.setItem(KEY, String(next));
      } catch {
        // A browser that refuses storage keeps the width until the panel closes.
      }
    },
  ];
}

/**
 * The handle on the left edge of the panel, drawn like the one of the Moonstone ResizableBox, which
 * resizes from its right edge only.
 */
export function ResizeHandle({
  width,
  onResize,
}: {
  width: number;
  onResize: (width: number) => void;
}) {
  const { t } = useTranslation(NAMESPACE);
  const drag = useRef<{ x: number; width: number } | null>(null);

  const start = (event: PointerEvent<HTMLDivElement>) => {
    event.currentTarget.setPointerCapture(event.pointerId);
    drag.current = { x: event.clientX, width };
  };
  const move = (event: PointerEvent<HTMLDivElement>) => {
    if (drag.current) {
      onResize(clamp(drag.current.width + drag.current.x - event.clientX));
    }
  };
  const stop = () => {
    drag.current = null;
  };
  const key = (event: KeyboardEvent<HTMLDivElement>) => {
    const delta = { ArrowLeft: STEP, ArrowRight: -STEP }[event.key];
    if (delta) {
      event.preventDefault();
      onResize(clamp(width + delta));
    }
  };

  return (
    <div
      // oxlint-disable-next-line jsx-a11y/prefer-tag-over-role -- an hr cannot hold the icon
      role="separator"
      aria-orientation="vertical"
      aria-label={t("panel.resize")}
      aria-valuenow={width}
      aria-valuemin={MIN_WIDTH}
      tabIndex={0}
      className={styles.handle}
      onPointerDown={start}
      onPointerMove={move}
      onPointerUp={stop}
      onPointerCancel={stop}
      onKeyDown={key}
    >
      <HandleResize size="big" className={styles.handleIcon} />
    </div>
  );
}
