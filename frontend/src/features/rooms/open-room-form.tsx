import { useQueryClient } from "@tanstack/react-query";
import { useActionState, useId } from "react";
import { useNavigate } from "react-router";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { errorMessage } from "@/lib/api/client";
import { openRoom, roomKeys } from "@/lib/api/rooms";

type State = { error?: string; name?: string };

export function OpenRoomForm() {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const id = useId();
  const [state, formAction, pending] = useActionState(
    async (_prev: State, formData: FormData): Promise<State> => {
      const name = String(formData.get("name") ?? "").trim();
      if (!name) return { error: "방 이름을 입력해 주세요." };
      try {
        const room = await openRoom(name);
        queryClient.setQueryData(roomKeys.detail(room.id), room);
        await queryClient.invalidateQueries({ queryKey: roomKeys.list });
        await navigate(`/rooms/${room.id}`);
        return {};
      } catch (e) {
        return { error: errorMessage(e), name };
      }
    },
    {},
  );

  return (
    <form action={formAction} className="flex flex-col gap-2">
      <Label htmlFor={id}>새 방 이름</Label>
      <div className="flex gap-2">
        <Input
          id={id}
          name="name"
          maxLength={50}
          required
          placeholder="예) 우리 가족, 금요일 강남역"
          defaultValue={state.name}
        />
        <Button type="submit" disabled={pending}>
          만들기
        </Button>
      </div>
      {state.error && (
        <p role="alert" className="text-sm text-destructive">
          {state.error}
        </p>
      )}
    </form>
  );
}
