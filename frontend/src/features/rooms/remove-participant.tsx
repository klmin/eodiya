import { useMutation, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { removeParticipant, type Room, roomKeys } from "@/lib/api/rooms";

type Participant = Room["participants"][number];

export function RemoveParticipant({
  roomId,
  participant: { memberId, nickname },
}: {
  roomId: string;
  participant: Participant;
}) {
  const queryClient = useQueryClient();
  const { mutate, isPending, error } = useMutation({
    mutationFn: () => removeParticipant(roomId, memberId),
    onSuccess: (room) => queryClient.setQueryData(roomKeys.detail(roomId), room),
  });

  return (
    <>
      {error && (
        <span role="alert" className="text-destructive">
          {errorMessage(error)}
        </span>
      )}
      <Button
        variant="outline"
        size="sm"
        aria-label={`${nickname} 내보내기`}
        disabled={isPending}
        onClick={() => {
          if (window.confirm(`${nickname}님을 내보낼까요? 초대 링크도 새로 바뀝니다.`)) mutate();
        }}
      >
        내보내기
      </Button>
    </>
  );
}
