import { useInfiniteQuery } from "@tanstack/react-query";

import { LoadError, Loading } from "@/components/query-state";
import { Button } from "@/components/ui/button";
import { blockKeys, listBlocked } from "@/lib/api/blocks";

import { BlockButton } from "./block-button";

/** 같은 방에 없는 사람도 여기서 풀 수 있다. */
export function BlockedList() {
  const query = useInfiniteQuery({
    queryKey: blockKeys.list,
    queryFn: ({ pageParam, signal }) => listBlocked(pageParam, signal),
    initialPageParam: null as string | null,
    getNextPageParam: (page) => page.nextCursor,
  });
  if (query.isPending) return <Loading />;
  if (query.error) return <LoadError error={query.error} onRetry={() => void query.refetch()} />;

  const members = query.data.pages.flatMap((page) => page.members);
  if (members.length === 0) {
    return <p className="text-sm text-muted-foreground">차단한 사람이 없어요.</p>;
  }
  return (
    <div className="flex flex-col gap-3">
      <ul aria-label="차단한 사람" className="flex flex-col divide-y rounded-lg border">
        {members.map((member) => (
          <li key={member.memberId} className="flex items-center justify-between gap-4 p-3">
            <span>{member.nickname}</span>
            <span className="flex items-center gap-2">
              <BlockButton {...member} blocked />
            </span>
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
