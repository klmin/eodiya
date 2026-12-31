import { useQueryClient } from "@tanstack/react-query";
import { useActionState, useState } from "react";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { errorMessage } from "@/lib/api/client";
import { renameRoom, type Room, roomKeys } from "@/lib/api/rooms";

type State = { error?: string; name?: string };

/** 방 이름. 방장은 여기서 바로 바꾼다. */
export function RoomTitle({ room, isOwner }: { room: Room; isOwner: boolean }) {
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState(false);
  const [state, formAction, pending] = useActionState(
    async (_prev: State, formData: FormData): Promise<State> => {
      const name = String(formData.get("name") ?? "").trim();
      if (!name) return { error: "방 이름을 입력해 주세요." };
      try {
        queryClient.setQueryData(roomKeys.detail(room.id), await renameRoom(room.id, name));
        void queryClient.invalidateQueries({ queryKey: roomKeys.list });
        setEditing(false);
        return {};
      } catch (e) {
        return { error: errorMessage(e), name };
      }
    },
    {},
  );

  if (!editing || !isOwner) {
    return (
      <div className="flex items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold wrap-anywhere">{room.name}</h1>
        {isOwner && (
          <Button variant="ghost" size="sm" onClick={() => setEditing(true)}>
            이름 바꾸기
          </Button>
        )}
      </div>
    );
  }
  return (
    <form action={formAction} className="flex flex-col gap-2">
      <div className="flex gap-2">
        <Input
          aria-label="방 이름"
          name="name"
          maxLength={50}
          required
          autoFocus
          defaultValue={state.name ?? room.name}
        />
        <Button type="submit" disabled={pending}>
          저장
        </Button>
        <Button
          type="button"
          variant="outline"
          disabled={pending}
          onClick={() => setEditing(false)}
        >
          취소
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
