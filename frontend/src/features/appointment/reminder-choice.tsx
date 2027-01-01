import { useQueryClient } from "@tanstack/react-query";
import { startTransition, useActionState } from "react";

import { Button } from "@/components/ui/button";
import type { ActionState } from "@/lib/action-state";
import { type Reminder, type Room, roomKeys } from "@/lib/api/rooms";

import { submitReminder } from "./actions";
import { REMINDERS } from "./reminder";

/** 약속을 나에게 얼마 전에 알릴지. 다른 사람은 모른다. */
export function ReminderChoice({ room }: { room: Room }) {
  const queryClient = useQueryClient();
  const [state, choose, pending] = useActionState(
    async (_prev: ActionState, reminder: Reminder): Promise<ActionState> => {
      const result = await submitReminder(room.id, reminder);
      // 응답을 받지 못했어도 바뀌었을 수 있어 실패해도 다시 읽는다
      await queryClient.invalidateQueries({ queryKey: roomKeys.detail(room.id) });
      return result;
    },
    {},
  );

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
            disabled={pending}
            onClick={() => room.reminder !== value && startTransition(() => choose(value))}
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
      {state.error && (
        <p role="alert" className="text-destructive">
          {state.error}
        </p>
      )}
    </div>
  );
}
