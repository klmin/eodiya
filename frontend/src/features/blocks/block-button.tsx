import { useMutation, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { blockKeys, setBlocked } from "@/lib/api/blocks";
import { errorMessage } from "@/lib/api/client";
import { roomKeys } from "@/lib/api/rooms";

export function BlockButton({
  memberId,
  nickname,
  blocked,
}: {
  memberId: string;
  nickname: string;
  blocked: boolean;
}) {
  const queryClient = useQueryClient();
  const { mutate, isPending, error } = useMutation({
    mutationFn: () => setBlocked(memberId, !blocked),
    // 응답을 받지 못했어도 바뀌었을 수 있어 실패해도 다시 읽는다
    onSettled: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: roomKeys.all }),
        queryClient.invalidateQueries({ queryKey: blockKeys.list }),
      ]),
  });
  const action = blocked ? "차단 풀기" : "차단";

  return (
    <>
      {error && (
        <span role="alert" className="text-xs text-destructive">
          {errorMessage(error)}
        </span>
      )}
      <Button
        variant="outline"
        size="sm"
        aria-label={`${nickname} ${action}`}
        disabled={isPending}
        onClick={() => {
          if (
            blocked ||
            window.confirm(
              `${nickname}님을 차단할까요? 서로의 위치가 보이지 않고, 이 사람의 메시지와 알림을 받지 않습니다. 상대에게 알리지 않아요.`,
            )
          )
            mutate();
        }}
      >
        {action}
      </Button>
    </>
  );
}
