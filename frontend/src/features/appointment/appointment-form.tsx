import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { errorMessage } from "@/lib/api/client";
import { type Appointment, roomKeys, saveAppointment } from "@/lib/api/rooms";

import { timeText, toLocalInput } from "@/lib/local-time";
import { type Repeat, REPEAT_LABELS, repeatText } from "./repeat";

type Props = {
  roomId: string;
  appointment: Appointment | null;
  /** 미리 채울 만날 곳 */ place?: string;
  onClose: () => void;
};

const CHOICES: { value: Repeat | undefined; label: string }[] = [
  { value: undefined, label: "한 번만" },
  ...(Object.keys(REPEAT_LABELS) as Repeat[]).map((value) => ({
    value,
    label: REPEAT_LABELS[value],
  })),
];

export function AppointmentForm({ roomId, appointment, place: proposed, onClose }: Props) {
  const queryClient = useQueryClient();
  const [opened] = useState(appointment);
  const changed =
    opened?.place !== appointment?.place ||
    opened?.startsAt !== appointment?.startsAt ||
    opened?.repeat !== appointment?.repeat ||
    opened?.until !== appointment?.until;
  const [place, setPlace] = useState(proposed ?? appointment?.place ?? "");
  const [time, setTime] = useState(appointment ? toLocalInput(new Date(appointment.startsAt)) : "");
  const [repeat, setRepeat] = useState(appointment?.repeat);
  const [until, setUntil] = useState(appointment?.until ?? "");
  const { mutate, isPending, error } = useMutation({
    mutationFn: () =>
      saveAppointment(roomId, {
        place: place.trim(),
        startsAt: new Date(time).toISOString(),
        repeat,
        until: (repeat && until) || undefined,
      }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: roomKeys.appointment(roomId) });
      onClose();
    },
  });

  return (
    <form
      className="flex flex-col gap-3"
      onSubmit={(event) => {
        event.preventDefault();
        if (place.trim() && time && !isPending) mutate();
      }}
    >
      <Input
        aria-label="만날 곳"
        placeholder="만날 곳 (예: 강남역 11번 출구)"
        maxLength={50}
        required
        value={place}
        onChange={(event) => setPlace(event.target.value)}
      />
      <Input
        aria-label="만날 시각"
        autoFocus={proposed !== undefined}
        type="datetime-local"
        required
        value={time}
        onChange={(event) => setTime(event.target.value)}
      />
      <div role="group" aria-label="되풀이" className="flex flex-wrap gap-2">
        {CHOICES.map(({ value, label }) => (
          <Button
            key={label}
            type="button"
            size="sm"
            variant={repeat === value ? "default" : "outline"}
            aria-pressed={repeat === value}
            onClick={() => setRepeat(value)}
          >
            {label}
          </Button>
        ))}
      </div>
      {repeat && (
        <label className="flex flex-wrap items-center gap-2">
          <span>끝나는 날</span>
          <Input
            type="date"
            className="w-auto"
            value={until}
            onChange={(event) => setUntil(event.target.value)}
          />
          <span className="text-xs text-muted-foreground">비워 두면 취소할 때까지 이어져요.</span>
        </label>
      )}
      <p className="text-xs text-muted-foreground">
        방에 있는 모두에게 보여요. 각자 고른 때에 알려 드려요. 처음에는 30분 전이에요.
      </p>
      {changed && !isPending && (
        <p role="status">
          {appointment
            ? `그사이 다른 사람이 약속을 바꿨어요: ${timeText(appointment.startsAt)}, ${appointment.place}${appointment.repeat ? ` (${repeatText(appointment)})` : ""}`
            : "그사이 다른 사람이 약속을 취소했어요."}
        </p>
      )}
      <div className="flex gap-2">
        <Button type="submit" size="sm" disabled={isPending || !place.trim() || !time}>
          정하기
        </Button>
        <Button type="button" size="sm" variant="outline" disabled={isPending} onClick={onClose}>
          닫기
        </Button>
      </div>
      {error && (
        <p role="alert" className="text-destructive">
          {errorMessage(error)}
        </p>
      )}
    </form>
  );
}
