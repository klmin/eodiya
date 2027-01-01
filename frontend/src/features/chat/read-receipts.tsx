import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useActionState } from "react";

import { FormError } from "@/components/form-field";
import { LoadError, Loading } from "@/components/query-state";
import { Button } from "@/components/ui/button";
import type { ActionState } from "@/lib/action-state";
import { getReadReceipts, roomKeys } from "@/lib/api/rooms";

import { submitReadReceipts } from "./actions";

/** 모든 방에 해당하는 읽음 표시. 열려 있는 방은 서버의 신호로 바뀐다. */
export function ReadReceipts() {
  const queryClient = useQueryClient();
  const { data, error, refetch } = useQuery({
    queryKey: roomKeys.readReceipts,
    queryFn: ({ signal }) => getReadReceipts(signal),
  });
  const [state, formAction, pending] = useActionState(async (): Promise<ActionState> => {
    const result = await submitReadReceipts(!data);
    // 응답을 받지 못했어도 바뀌었을 수 있어 실패해도 다시 읽는다
    await queryClient.invalidateQueries({ queryKey: roomKeys.readReceipts });
    return result;
  }, {});

  if (data === undefined) {
    return error ? <LoadError error={error} onRetry={() => void refetch()} /> : <Loading />;
  }
  return (
    <form action={formAction} className="flex flex-col gap-4">
      <p className="text-sm text-muted-foreground">
        {data
          ? "끄면 내가 읽었는지 다른 사람에게 보이지 않아요. 대신 나도 다른 사람이 읽었는지 볼 수 없어요."
          : "꺼 두었어요. 내가 읽었는지도, 다른 사람이 읽었는지도 보이지 않아요. 켜면 그동안 읽은 것도 보여요."}
      </p>
      <FormError message={state.error} />
      <Button type="submit" variant="outline" disabled={pending}>
        {data ? "읽음 표시 끄기" : "읽음 표시 켜기"}
      </Button>
    </form>
  );
}
