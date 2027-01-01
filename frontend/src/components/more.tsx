import type { ReactNode } from "react";

/** 가끔 쓰는 버튼을 접어 둔다. */
export function More({ label, children }: { label: ReactNode; children: ReactNode }) {
  return (
    <details>
      <summary className="w-fit cursor-pointer text-xs text-muted-foreground underline-offset-2 hover:underline">
        {label}
      </summary>
      <div className="mt-2 flex flex-wrap gap-2">{children}</div>
    </details>
  );
}
