import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useNavigate } from "react-router";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { deleteRoom, leaveRoom, type Room, roomKeys } from "@/lib/api/rooms";

export function LeaveRoom({ room, isOwner }: { room: Room; isOwner: boolean }) {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const { mutate, isPending, error } = useMutation({
    mutationFn: (action: "leave" | "delete") =>
      action === "leave" ? leaveRoom(room.id) : deleteRoom(room.id),
    onSuccess: async () => {
      await navigate("/");
      queryClient.removeQueries({ queryKey: roomKeys.detail(room.id) });
      await queryClient.invalidateQueries({ queryKey: roomKeys.list });
    },
  });

  function confirmThen(action: "leave" | "delete", message: string) {
    if (window.confirm(message)) mutate(action);
  }

  return (
    <div className="flex flex-col gap-2">
      <div className="flex gap-2">
        <Button
          variant="outline"
          size="sm"
          disabled={isPending}
          onClick={() => confirmThen("leave", "이 방에서 나갈까요?")}
        >
          방 나가기
        </Button>
        {isOwner && (
          <Button
            variant="ghost"
            size="sm"
            className="text-destructive"
            disabled={isPending}
            onClick={() => confirmThen("delete", "방을 없애면 모두 나가게 됩니다. 없앨까요?")}
          >
            방 없애기
          </Button>
        )}
      </div>
      {error && (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(error)}
        </p>
      )}
    </div>
  );
}
