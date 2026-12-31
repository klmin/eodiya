import { useMutation } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import type { Destination } from "@/lib/api/live";
import { sendMessage } from "@/lib/api/messages";

import { distanceKm, distanceText, minutesText, type TravelMode, travelMinutes } from "./estimate";

const MODES: { mode: TravelMode; label: string }[] = [
  { mode: "WALK", label: "걸어서" },
  { mode: "CAR", label: "차로" },
];
const MAX_WALK_MINUTES = 120;
const MAX_ACCURACY_METERS = 500;

/**
 * 목적지까지 남은 거리와 시간. 내 화면에서만 계산한다.
 * 위치가 보이는 친구에게 남은 거리까지 계속 보이면 목적지(집일 수 있다)를 짐작할 수 있어, 방에는 누를 때만 알린다.
 */
export function ArrivalEstimate({
  roomId,
  from,
  accuracy,
  destination,
}: {
  roomId: string;
  from: { latitude: number; longitude: number };
  /** 내 위치의 오차 반경(m) */
  accuracy: number;
  destination: Destination;
}) {
  const tell = useMutation({
    mutationFn: (message: { text: string; requestId: string }) => sendMessage(roomId, message),
  });

  function announce(text: string) {
    // 응답을 받지 못해 같은 말을 다시 보내면 방에 두 번 남지 않게 한다
    const same = tell.isError && tell.variables.text === text;
    tell.mutate({ text, requestId: same ? tell.variables.requestId : crypto.randomUUID() });
  }

  if (accuracy > MAX_ACCURACY_METERS) {
    return (
      <p className="text-sm text-muted-foreground">
        내 위치가 정확하지 않아 남은 시간을 알 수 없어요.
      </p>
    );
  }
  const km = distanceKm(from, destination);
  const estimates = MODES.map((m) => ({ ...m, minutes: travelMinutes(km, m.mode) })).filter(
    ({ mode, minutes }) => mode !== "WALK" || minutes <= MAX_WALK_MINUTES,
  );
  return (
    <section aria-label="도착 예정" className="flex flex-col gap-2 rounded-lg border p-4 text-sm">
      <p>
        목적지까지 직선으로 <strong>{distanceText(km)}</strong> 남았어요. 도착 예정을 방에 알릴까요?
      </p>
      <div className="flex flex-wrap gap-2">
        {estimates.map(({ mode, label, minutes }) => (
          <Button
            key={mode}
            size="sm"
            variant="outline"
            disabled={tell.isPending}
            onClick={() => announce(arrivalMessage(minutes, label))}
          >
            {label} {minutesText(minutes)}쯤
          </Button>
        ))}
      </div>
      <p className="text-xs text-muted-foreground">
        직선거리로 어림잡은 시간이에요. 누르면 도착할 시각만 방에 메시지로 보내요.
      </p>
      {tell.isSuccess && <p role="status">방에 알렸어요.</p>}
      {tell.error && (
        <p role="alert" className="text-destructive">
          {errorMessage(tell.error)}
        </p>
      )}
    </section>
  );
}

// 메시지는 나중에 읽을 수 있어 남은 시간이 아니라 시각을 적는다
function arrivalMessage(minutes: number, label: string): string {
  const time = new Date(Date.now() + minutes * 60_000).toLocaleTimeString("ko-KR", {
    hour: "numeric",
    minute: "2-digit",
  });
  return `🕐 ${time}쯤 도착할 것 같아요. (${label})`;
}
