import { useMutation, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { type Room, roomKeys, setReminder } from "@/lib/api/rooms";

import { REMINDERS } from "./reminder";

/** 약속을 나에게 얼마 전에 알릴지. 다른 사람은 모른다. */
export function ReminderChoice({ room }: { room: Room }) {
  const queryClient = useQueryClient();
  const { mutate, isPending, error } = useMutation({
    mutationFn: (reminder: Room["reminder"]) => setReminder(room.id, reminder),
    onSettled: () => queryClient.invalidateQueries({ queryKey: roomKeys.detail(room.id) }),
  });

  return (
    <div className="flex flex-col gap-2">
      <div role="group" aria-label="나에게 알릴 때" className="flex flex-wrap items-center gap-2">
        <span>{room.muted ? "🔕" : "🔔"}</span>
        {REMINDERS.map(({ value, label }) => (
          <Button
            key={value}
            size="sm"
            variant={room.reminder === value ? "default" : "outline"}
            aria-pressed={room.reminder === value}
            disabled={isPending}
            onClick={() => room.reminder !== value && mutate(value)}
          >
            {label}
          </Button>
        ))}
      </div>
      <p className="text-xs text-muted-foreground">
        {room.muted
          ? "이 방의 알림을 꺼서 약속 알림도 오지 않아요."
          : "나에게만 해당해요. 이미 지난 때를 고르면 다음 약속부터 알려요."}
      </p>
      {error && (
        <p role="alert" className="text-destructive">
          {errorMessage(error)}
        </p>
      )}
    </div>
  );
}
