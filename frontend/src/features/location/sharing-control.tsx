import { useMutation, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { sharingKey, type SharingPeriod, startSharing, stopSharing } from "@/lib/api/live";

const PERIODS: { value: SharingPeriod; label: string }[] = [
  { value: "ONE_HOUR", label: "1시간" },
  { value: "TODAY", label: "오늘까지" },
  { value: "UNTIL_OFF", label: "끌 때까지" },
];

type Props = { roomId: string; sharing: boolean; expiresAt?: string | null };

export function SharingControl({ roomId, sharing, expiresAt }: Props) {
  const queryClient = useQueryClient();
  // null 이면 끄기
  const { mutate, isPending, error } = useMutation({
    mutationFn: async (period: SharingPeriod | null) => {
      await (period ? startSharing(roomId, period) : stopSharing(roomId));
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: sharingKey }),
  });

  return (
    <section aria-label="내 위치 공유" className="flex flex-col gap-3 rounded-lg border p-4">
      {sharing ? (
        <div className="flex items-center justify-between gap-4">
          <p className="text-sm">
            <span className="font-medium">위치 공유 중</span>
            <span className="text-muted-foreground"> · {untilText(expiresAt)}</span>
          </p>
          <Button variant="destructive" size="sm" disabled={isPending} onClick={() => mutate(null)}>
            끄기
          </Button>
        </div>
      ) : (
        <>
          <p className="text-sm">
            위치 공유를 켜면 이 방에서 <strong>같이 켠 사람</strong>과 서로 볼 수 있어요.
          </p>
          <div className="flex gap-2">
            {PERIODS.map(({ value, label }) => (
              <Button key={value} size="sm" disabled={isPending} onClick={() => mutate(value)}>
                {label}
              </Button>
            ))}
          </div>
        </>
      )}
      {error && (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(error)}
        </p>
      )}
    </section>
  );
}

function untilText(expiresAt?: string | null): string {
  if (!expiresAt) return "끌 때까지";
  const time = new Date(expiresAt).toLocaleTimeString("ko-KR", {
    hour: "numeric",
    minute: "2-digit",
  });
  return `${time}까지`;
}
