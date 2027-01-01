import { useQueryClient } from "@tanstack/react-query";
import { useActionState, useState } from "react";

import { FormError } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import type { ActionState } from "@/lib/action-state";
import { type Appointment, roomKeys } from "@/lib/api/rooms";

import { submitMove } from "./actions";
import { toLocalInput } from "@/lib/local-time";

type Props = { roomId: string; appointment: Appointment; onClose: () => void };

/** 되풀이하는 약속의 이번 것만 시각을 옮긴다. */
export function MoveForm({ roomId, appointment, onClose }: Props) {
  const queryClient = useQueryClient();
  // 고치는 사이에 바뀌었으면 처음 본 것을 보내 거절되게 한다. 다시 누르면 지금 것을 바꾼다
  const [seen, setSeen] = useState(appointment);
  const [time, setTime] = useState(toLocalInput(new Date(appointment.startsAt)));
  const [state, formAction, pending] = useActionState(async (): Promise<ActionState> => {
    const result = await submitMove(roomId, seen, time);
    await queryClient.invalidateQueries({ queryKey: roomKeys.appointment(roomId) });
    if (result.done) onClose();
    else setSeen(queryClient.getQueryData<Appointment>(roomKeys.appointment(roomId)) ?? seen);
    return result;
  }, {});

  return (
    <form action={formAction} className="flex flex-col gap-3">
      <p className="font-medium wrap-anywhere">📅 {appointment.place}</p>
      <label className="flex flex-col gap-1">
        <span>이번 시각</span>
        <Input
          type="datetime-local"
          required
          value={time}
          onChange={(event) => setTime(event.target.value)}
        />
      </label>
      <p className="text-xs text-muted-foreground">
        다음 약속부터는 원래 시각이에요. 가는지는 다시 물어봐요.
      </p>
      <div className="flex gap-2">
        <Button type="submit" size="sm" disabled={pending || !time}>
          바꾸기
        </Button>
        <Button type="button" size="sm" variant="outline" disabled={pending} onClick={onClose}>
          닫기
        </Button>
      </div>
      <FormError message={state.error} />
    </form>
  );
}
