import type { ReactNode } from "react";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { isApp } from "@/lib/platform";

type Props = {
  /** 정했는지. 어디인지는 지도에 보인다 */
  chosen: boolean;
  /** 지도에서 고르는 중 */
  picking: boolean;
  isPending: boolean;
  error: Error | null;
  onPickingChange: (picking: boolean) => void;
  onClear: () => void;
  /** 아직 정하지 않았을 때 보일, 정하는 다른 방법 */
  children?: ReactNode;
};

export function DestinationControl({
  chosen,
  picking,
  isPending,
  error,
  onPickingChange,
  onClear,
  children,
}: Props) {
  return (
    <section aria-label="도착 알림" className="flex flex-col gap-2 rounded-lg border p-4 text-sm">
      <div className="flex items-center justify-between gap-4">
        <p>
          {picking
            ? "지도에서 목적지를 눌러 주세요."
            : chosen
              ? "🏁 도착하면 방에 알리고 위치 공유를 꺼요."
              : "도착하면 방에 알릴까요?"}
        </p>
        {picking ? (
          <Button size="sm" variant="outline" onClick={() => onPickingChange(false)}>
            취소
          </Button>
        ) : chosen ? (
          <Button size="sm" variant="outline" disabled={isPending} onClick={onClear}>
            지우기
          </Button>
        ) : (
          <Button
            size="sm"
            variant="outline"
            disabled={isPending}
            onClick={() => onPickingChange(true)}
          >
            목적지 정하기
          </Button>
        )}
      </div>
      {!chosen && !picking && children}
      <p className="text-xs text-muted-foreground">
        목적지는 나에게만 보여요. 이 기기가 도착해야 알려요.
        {!isApp() && " 화면을 켜 두어야 도착을 알 수 있어요."}
      </p>
      {error && (
        <p role="alert" className="text-destructive">
          {errorMessage(error)}
        </p>
      )}
    </section>
  );
}
