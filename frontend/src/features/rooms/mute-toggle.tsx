import { useMutation, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { type Room, roomKeys, setRoomMuted } from "@/lib/api/rooms";

/** 이 방의 새 메시지 알림. 내 모든 기기에 해당하고, 다른 사람은 모른다. */
export function MuteToggle({ room }: { room: Room }) {
  const queryClient = useQueryClient();
  const { mutate, isPending, error } = useMutation({
    mutationFn: () => setRoomMuted(room.id, !room.muted),
    // 응답을 받지 못했어도 바뀌었을 수 있어 실패해도 다시 읽는다
    onSettled: () => queryClient.invalidateQueries({ queryKey: roomKeys.all }),
  });

  return (
    <div className="flex flex-col gap-2">
      <div className="flex items-center justify-between gap-4 text-sm">
        <span>{room.muted ? "🔕 이 방의 알림을 껐어요" : "🔔 이 방의 새 메시지 알림"}</span>
        <Button size="sm" variant="outline" disabled={isPending} onClick={() => mutate()}>
          {room.muted ? "알림 켜기" : "알림 끄기"}
        </Button>
      </div>
      {error && (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(error)}
        </p>
      )}
    </div>
  );
}
