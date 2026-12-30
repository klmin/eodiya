import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useNavigate, useParams } from "react-router";

import { NotFoundMessage } from "@/components/not-found-message";
import { LoadError, Loading } from "@/components/query-state";
import { Button } from "@/components/ui/button";
import { ApiError, errorMessage } from "@/lib/api/client";
import { getInvitation, isInviteCode, joinRoom, roomKeys } from "@/lib/api/rooms";

export function JoinPage() {
  const { code } = useParams();
  return (
    <main className="mx-auto flex w-full max-w-sm flex-1 flex-col justify-center gap-6 px-4 py-12">
      {isInviteCode(code) ? <Invitation code={code} /> : <NotFoundMessage />}
    </main>
  );
}

function Invitation({ code }: { code: string }) {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const { data, isPending, error, refetch } = useQuery({
    queryKey: roomKeys.invitation(code),
    queryFn: ({ signal }) => getInvitation(code, signal),
  });
  const join = useMutation({
    mutationFn: () => joinRoom(code),
    onSuccess: async (room) => {
      queryClient.setQueryData(roomKeys.detail(room.id), room);
      await queryClient.invalidateQueries({ queryKey: roomKeys.list });
      await navigate(`/rooms/${room.id}`, { replace: true });
    },
  });

  if (isPending) return <Loading />;
  if (error instanceof ApiError && error.status === 404) {
    return <p className="text-center">초대 링크가 바뀌었거나 방이 없어졌어요.</p>;
  }
  if (error) return <LoadError error={error} onRetry={() => void refetch()} />;
  return (
    <div className="flex flex-col gap-4 text-center">
      <h1 className="text-2xl font-semibold">{data.roomName}</h1>
      <p className="text-sm text-muted-foreground">
        {data.ownerNickname}님의 방 · {data.participantCount}명 참여 중
      </p>
      <Button disabled={join.isPending} onClick={() => join.mutate()}>
        들어가기
      </Button>
      <p className="text-xs text-muted-foreground">
        들어가도 위치는 바로 공유되지 않아요. 방에서 직접 켜야 해요.
      </p>
      {join.error && (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(join.error)}
        </p>
      )}
    </div>
  );
}
