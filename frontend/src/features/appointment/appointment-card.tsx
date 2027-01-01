import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";

import { More } from "@/components/more";
import { Button } from "@/components/ui/button";
import { useNow } from "@/features/location/use-now";
import { errorMessage } from "@/lib/api/client";
import type { LiveRoom } from "@/lib/api/live";
import {
  type Appointment,
  calendarUrl,
  getAppointment,
  type Room,
  roomKeys,
  saveAppointment,
  skipAppointment,
} from "@/lib/api/rooms";

import { AppointmentAnswers } from "./appointment-answers";
import { AppointmentForm } from "./appointment-form";
import { timeText } from "@/lib/local-time";
import { isApp } from "@/lib/platform";
import { MoveForm } from "./move-form";
import { REMINDERS } from "./reminder";
import { ReminderChoice } from "./reminder-choice";
import { repeatText } from "./repeat";

const MINUTE_MS = 60_000;
const SOON_MINUTES = 30;
const KEPT_MS = 180 * MINUTE_MS;
const DAY_MS = 1440 * MINUTE_MS;

/** 방의 약속. 시간이 되어도 위치 공유를 켜지 않고, 켤지 묻기만 한다. */
export function AppointmentCard({
  room,
  myId,
  live,
  place,
  onPlaceDone,
}: {
  room: Room;
  myId: string;
  live: LiveRoom | null;
  /** 있으면 이 장소로 정하는 폼을 연다 */
  place: string | null;
  onPlaceDone: () => void;
}) {
  const roomId = room.id;
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState<"all" | "once" | null>(null);
  const { data, error } = useQuery({
    queryKey: roomKeys.appointment(roomId),
    queryFn: ({ signal }) => getAppointment(roomId, signal),
    refetchInterval: ({ state }) => (state.data ? untilOver(state.data) : false),
  });
  // 취소하거나 이번만 건너뛴다
  const change = useMutation({
    mutationFn: (skipped: Appointment | null) =>
      skipped ? skipAppointment(roomId, skipped) : saveAppointment(roomId, null),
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
  const declined = data?.answers.some((a) => a.memberId === myId && !a.going);
  return (
    <section aria-label="약속" className="flex flex-col gap-3 rounded-lg border p-4 text-sm">
      {data !== undefined && place !== null ? (
        <AppointmentForm
          key={place}
          roomId={roomId}
          appointment={data}
          place={place}
          onClose={() => {
            setEditing(null);
            onPlaceDone();
          }}
        />
      ) : editing === "once" && data ? (
        <MoveForm roomId={roomId} appointment={data} onClose={() => setEditing(null)} />
      ) : editing ? (
        <AppointmentForm
          roomId={roomId}
          appointment={data ?? null}
          onClose={() => setEditing(null)}
        />
      ) : data ? (
        <>
          <Details
            room={room}
            appointment={data}
            notSharing={live?.sharing === false && !declined}
          />
          <AppointmentAnswers room={room} myId={myId} appointment={data} />
          <ReminderChoice room={room} />
          <More label="약속 바꾸기·취소">
            <Button size="sm" variant="outline" onClick={() => setEditing("all")}>
              약속 바꾸기
            </Button>
            {data.repeat && (
              <>
                <Button size="sm" variant="ghost" onClick={() => setEditing("once")}>
                  이번만 시각 바꾸기
                </Button>
                <Button
                  size="sm"
                  variant="ghost"
                  disabled={change.isPending}
                  onClick={() => {
                    if (window.confirm("이번 약속만 건너뛸까요? 다음 약속으로 넘어가요.")) {
                      change.mutate(data);
                    }
                  }}
                >
                  이번만 건너뛰기
                </Button>
              </>
            )}
            <Button
              size="sm"
              variant="ghost"
              disabled={change.isPending}
              onClick={() => {
                const question = data.repeat
                  ? "되풀이하는 약속을 모두 취소할까요? 방에 있는 모두에게서 없어져요."
                  : "약속을 취소할까요? 방에 있는 모두에게서 없어져요.";
                if (window.confirm(question)) {
                  change.mutate(null);
                }
              }}
            >
              약속 취소
            </Button>
          </More>
        </>
      ) : data === null ? (
        <div className="flex items-center justify-between gap-4">
          <p>언제 어디서 만날까요?</p>
          <Button size="sm" variant="outline" onClick={() => setEditing("all")}>
            약속 정하기
          </Button>
        </div>
      ) : null}
      {!editing && place === null && (change.error ?? error) && (
        <p role="alert" className="text-destructive">
          {errorMessage(change.error ?? error)}
        </p>
      )}
    </section>
  );
}

// 켜 둔 화면에도 끝난 약속이 남지 않게, 서버가 지우거나 다음 것으로 넘길 때쯤 다시 읽는다. 타이머는 하루 넘게 걸지 않는다
function untilOver({ startsAt }: Appointment): number {
  const left = Date.parse(startsAt) + KEPT_MS - Date.now();
  return Math.min(Math.max(left, MINUTE_MS), DAY_MS);
}

function Details({
  room,
  appointment,
  notSharing,
}: {
  room: Room;
  appointment: Appointment;
  notSharing: boolean;
}) {
  const now = useNow();
  const startsAt = Date.parse(appointment.startsAt);
  // 더 일찍 알리게 했으면 알림을 누르고 들어왔을 때부터 묻는다
  const chosen = REMINDERS.find(({ value }) => value === room.reminder)?.minutes ?? 0;
  const soonMs = Math.max(SOON_MINUTES, chosen) * MINUTE_MS;
  return (
    <>
      <div>
        <p className="font-medium wrap-anywhere">📅 {appointment.place}</p>
        <p className="text-muted-foreground">
          <time dateTime={appointment.startsAt}>{timeText(appointment.startsAt)}</time>
          {appointment.repeat && ` · ${repeatText(appointment)}`}
          {" · "}
          <a
            className="underline"
            target="_blank"
            rel="noreferrer"
            href={`https://map.kakao.com/link/search/${encodeURIComponent(appointment.place)}`}
          >
            지도에서 찾기
          </a>
          {/* 앱의 화면은 파일을 받지 못한다 */}
          {!isApp() && (
            <>
              {" · "}
              <a className="underline" href={calendarUrl(room.id)}>
                캘린더에 넣기
              </a>
            </>
          )}
        </p>
      </div>
      {notSharing && startsAt - soonMs <= now && (
        <p role="status">
          {now < startsAt ? "곧 약속이에요." : "약속 시간이에요."} 위치를 공유할까요? 아래에서
          기간을 골라 켜 주세요.
        </p>
      )}
    </>
  );
}
