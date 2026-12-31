import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";

import { Button } from "@/components/ui/button";
import { useNow } from "@/features/location/use-now";
import { errorMessage } from "@/lib/api/client";
import type { LiveRoom } from "@/lib/api/live";
import { type Appointment, getAppointment, roomKeys, saveAppointment } from "@/lib/api/rooms";

import { AppointmentForm } from "./appointment-form";

const SOON_MS = 30 * 60_000;

/** 방의 약속. 시간이 되어도 위치 공유를 켜지 않고, 켤지 묻기만 한다. */
export function AppointmentCard({ roomId, live }: { roomId: string; live: LiveRoom | null }) {
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState(false);
  const { data, error } = useQuery({
    queryKey: roomKeys.appointment(roomId),
    queryFn: ({ signal }) => getAppointment(roomId, signal),
  });
  const cancel = useMutation({
    mutationFn: () => saveAppointment(roomId, null),
    onSettled: () => queryClient.invalidateQueries({ queryKey: roomKeys.appointment(roomId) }),
  });

  const latestMessageSeq = live?.latestMessageSeq;
  useEffect(() => {
    // 약속이 바뀌면 방에 메시지가 남는다
    if (latestMessageSeq !== undefined) {
      void queryClient.invalidateQueries({ queryKey: roomKeys.appointment(roomId) });
    }
  }, [latestMessageSeq, roomId, queryClient]);

  if (data === undefined && !error) return null;
  return (
    <section aria-label="약속" className="flex flex-col gap-3 rounded-lg border p-4 text-sm">
      {editing ? (
        <AppointmentForm
          roomId={roomId}
          appointment={data ?? null}
          onClose={() => setEditing(false)}
        />
      ) : data ? (
        <>
          <Details appointment={data} notSharing={live?.sharing === false} />
          <div className="flex gap-2">
            <Button size="sm" variant="outline" onClick={() => setEditing(true)}>
              약속 바꾸기
            </Button>
            <Button
              size="sm"
              variant="ghost"
              disabled={cancel.isPending}
              onClick={() => {
                if (window.confirm("약속을 취소할까요? 방에 있는 모두에게서 없어져요.")) {
                  cancel.mutate();
                }
              }}
            >
              약속 취소
            </Button>
          </div>
        </>
      ) : data === null ? (
        <div className="flex items-center justify-between gap-4">
          <p>언제 어디서 만날까요?</p>
          <Button size="sm" variant="outline" onClick={() => setEditing(true)}>
            약속 정하기
          </Button>
        </div>
      ) : null}
      {!editing && (cancel.error ?? error) && (
        <p role="alert" className="text-destructive">
          {errorMessage(cancel.error ?? error)}
        </p>
      )}
    </section>
  );
}

function Details({ appointment, notSharing }: { appointment: Appointment; notSharing: boolean }) {
  const now = useNow();
  const startsAt = Date.parse(appointment.startsAt);
  return (
    <>
      <div>
        <p className="font-medium wrap-anywhere">📅 {appointment.place}</p>
        <p className="text-muted-foreground">
          <time dateTime={appointment.startsAt}>{timeText(startsAt)}</time>
          {" · "}
          <a
            className="underline"
            target="_blank"
            rel="noreferrer"
            href={`https://map.kakao.com/link/search/${encodeURIComponent(appointment.place)}`}
          >
            지도에서 찾기
          </a>
        </p>
      </div>
      {notSharing && startsAt - SOON_MS <= now && (
        <p role="status">
          {now < startsAt ? "곧 약속이에요." : "약속 시간이에요."} 위치를 공유할까요? 아래에서
          기간을 골라 켜 주세요.
        </p>
      )}
    </>
  );
}

function timeText(time: number): string {
  return new Date(time).toLocaleString("ko-KR", {
    month: "long",
    day: "numeric",
    weekday: "short",
    hour: "numeric",
    minute: "2-digit",
  });
}
