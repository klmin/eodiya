import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";

import { Button } from "@/components/ui/button";
import { ApiError, errorMessage } from "@/lib/api/client";
import { getMySharings, sendPosition, sharingKey, stopSharing } from "@/lib/api/live";
import { isApp } from "@/lib/platform";

import { appPositionSource } from "./app-position-source";
import { browserPositionSource, type PositionError } from "./position-source";
import { reportPosition } from "./report-position";

const ERROR_TEXT: Record<PositionError, string> = {
  denied: "위치 권한이 꺼져 있어 보내지 못하고 있어요. 기기나 브라우저 설정에서 허용해 주세요.",
  unavailable: "지금 위치를 찾지 못하고 있어요.",
};

/**
 * 공유를 켠 방이 하나라도 있으면 기기 위치를 보내고, 어느 화면에서든 공유 중임을 보여 준다.
 * 방 화면이 아니라 여기서 보내야 화면을 옮겨 다녀도 끊기지 않는다.
 */
export function SharingReporter() {
  const queryClient = useQueryClient();
  const [positionError, setPositionError] = useState<PositionError | null>(null);
  const { data: sharings = [] } = useQuery({
    queryKey: sharingKey,
    queryFn: ({ signal }) => getMySharings(signal),
    // 다른 기기에서 끄거나 시간이 다 된 것을 따라간다
    refetchInterval: 30_000,
  });
  const stopAll = useMutation({
    mutationFn: () => Promise.all(sharings.map((s) => stopSharing(s.roomId))),
    onSettled: () => queryClient.invalidateQueries({ queryKey: sharingKey }),
  });
  const active = sharings.length > 0;

  useEffect(() => {
    if (!active) return;
    return reportPosition({
      source: isApp() ? appPositionSource : browserPositionSource,
      onStatus: setPositionError,
      send: async (position) => {
        try {
          await sendPosition(position);
        } catch (e) {
          // 백엔드에서는 이미 꺼졌다. active 가 바뀌어 멈춘다.
          // 앱의 화면이 꺼져 있으면 다시 읽기가 늦어질 수 있어 409(켠 방 없음)는 바로 반영한다
          if (e instanceof ApiError && e.status === 409) queryClient.setQueryData(sharingKey, []);
          if (e instanceof ApiError && (e.status === 409 || e.status === 401)) {
            void queryClient.invalidateQueries({ queryKey: sharingKey });
          }
          throw e;
        }
      },
    });
  }, [active, queryClient]);

  if (!active) return null;
  return (
    <aside
      aria-label="위치 공유 상태"
      className="sticky top-0 z-10 flex items-center justify-between gap-4 bg-primary px-4 py-2 text-sm text-primary-foreground"
    >
      <span role="status">
        📡 방 {sharings.length}곳에 위치 공유 중
        {positionError && <span className="block text-xs">{ERROR_TEXT[positionError]}</span>}
        {stopAll.error && <span className="block text-xs">{errorMessage(stopAll.error)}</span>}
      </span>
      <Button
        variant="secondary"
        size="sm"
        disabled={stopAll.isPending}
        onClick={() => stopAll.mutate()}
      >
        모두 끄기
      </Button>
    </aside>
  );
}
