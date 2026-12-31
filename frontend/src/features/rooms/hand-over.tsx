import { useMutation, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { handOverRoom, type Room, roomKeys } from "@/lib/api/rooms";

type Participant = Room["participants"][number];

export function HandOver({
  roomId,
  participant: { memberId, nickname },
}: {
  roomId: string;
  participant: Participant;
}) {
  const queryClient = useQueryClient();
  const { mutate, isPending, error } = useMutation({
    mutationFn: () => handOverRoom(roomId, memberId),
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
        aria-label={`${nickname}에게 방장 넘기기`}
        disabled={isPending}
        onClick={() => {
          if (
            window.confirm(
              `${nickname}님에게 방장을 넘길까요? 이제 내보내기, 이름과 초대 링크 바꾸기, 방 없애기는 ${nickname}님만 할 수 있어요.`,
            )
          )
            mutate();
        }}
      >
        방장 넘기기
      </Button>
    </>
  );
}
