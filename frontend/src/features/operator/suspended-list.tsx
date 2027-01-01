import { useInfiniteQuery, useQueryClient } from "@tanstack/react-query";

import { LoadError, Loading } from "@/components/query-state";
import { Button } from "@/components/ui/button";
import { listSuspended, operatorKeys } from "@/lib/api/operator";

import { submitSuspension } from "./actions";
import { OperatorButton } from "./operator-button";

const date = new Intl.DateTimeFormat("ko-KR", { dateStyle: "medium" });

export function SuspendedList() {
  const queryClient = useQueryClient();
  const query = useInfiniteQuery({
    queryKey: operatorKeys.suspended,
    queryFn: ({ pageParam, signal }) => listSuspended(pageParam, signal),
    initialPageParam: null as string | null,
    getNextPageParam: (page) => page.nextCursor,
  });
  if (query.isPending) return <Loading />;
  if (query.error) return <LoadError error={query.error} onRetry={() => void query.refetch()} />;

  const members = query.data.pages.flatMap((page) => page.members);
  if (members.length === 0)
    return <p className="text-sm text-muted-foreground">이용이 막힌 사람이 없어요.</p>;
  return (
    <div className="flex flex-col gap-3">
      <ul aria-label="이용이 막힌 사람" className="flex flex-col divide-y rounded-lg border">
        {members.map(({ memberId, nickname, suspendedAt }) => (
          <li key={memberId} className="flex items-center justify-between gap-4 p-3 text-sm">
            <span>
              {nickname}{" "}
              <span className="text-muted-foreground">
                {date.format(new Date(suspendedAt))}부터
              </span>
            </span>
            <OperatorButton
              label="풀기"
              question={`${nickname}님이 다시 쓸 수 있게 할까요?`}
              done="풀었어요."
              action={async () => {
                const state = await submitSuspension(memberId, false);
                await queryClient.invalidateQueries({ queryKey: operatorKeys.suspended });
                return state;
              }}
            />
          </li>
        ))}
      </ul>
      {query.hasNextPage && (
        <Button
          variant="outline"
          disabled={query.isFetchingNextPage}
          onClick={() => void query.fetchNextPage()}
        >
          더 보기
        </Button>
      )}
    </div>
  );
}
