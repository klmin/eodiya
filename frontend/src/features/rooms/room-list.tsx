import { useInfiniteQuery } from "@tanstack/react-query";
import { Link } from "react-router";

import { LoadError, Loading } from "@/components/query-state";
import { Button } from "@/components/ui/button";
import { listRooms, roomKeys } from "@/lib/api/rooms";

export function RoomList() {
  const query = useInfiniteQuery({
    queryKey: roomKeys.list,
    queryFn: ({ pageParam, signal }) => listRooms(pageParam, signal),
    initialPageParam: null as string | null,
    getNextPageParam: (page) => page.nextCursor,
  });
  if (query.isPending) return <Loading />;
  if (query.error) return <LoadError error={query.error} onRetry={() => void query.refetch()} />;

  const rooms = query.data.pages.flatMap((page) => page.rooms);
  if (rooms.length === 0) {
    return (
      <p className="rounded-lg border border-dashed p-6 text-center text-sm text-muted-foreground">
        아직 방이 없어요. 방을 만들고 링크를 보내 보세요.
      </p>
    );
  }
  return (
    <div className="flex flex-col gap-3">
      <ul className="flex flex-col divide-y rounded-lg border">
        {rooms.map((room) => (
          <li key={room.id}>
            <Link
              to={`/rooms/${room.id}`}
              className="flex items-center justify-between gap-4 p-4 hover:bg-accent"
            >
              <span className="truncate font-medium">{room.name}</span>
              <span className="shrink-0 text-sm text-muted-foreground">
                {room.participantCount}명
              </span>
            </Link>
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
