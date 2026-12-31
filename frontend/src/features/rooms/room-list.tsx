import { useInfiniteQuery } from "@tanstack/react-query";
import { Link } from "react-router";

import { LoadError, Loading } from "@/components/query-state";
import { Button } from "@/components/ui/button";
import { hiddenNotice } from "@/features/chat/hidden-notice";
import { listRooms, roomKeys } from "@/lib/api/rooms";

import { activityTime } from "./activity-time";

export function RoomList() {
  const query = useInfiniteQuery({
    queryKey: roomKeys.list,
    queryFn: ({ pageParam, signal }) => listRooms(pageParam, signal),
    initialPageParam: null as string | null,
    getNextPageParam: (page) => page.nextCursor,
    // 목록에는 실시간 연결이 없다. 화면이 보이는 동안만 다시 읽는다
    refetchInterval: 20_000,
  });
  if (query.isPending) return <Loading />;
  if (query.error) return <LoadError error={query.error} onRetry={() => void query.refetch()} />;

  // 읽는 사이에 대화가 오가면 순서가 바뀌어 같은 방이 두 페이지에 올 수 있다
  const rooms = [
    ...new Map(query.data.pages.flatMap((page) => page.rooms).map((r) => [r.id, r])).values(),
  ];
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
              <span className="flex min-w-0 flex-col">
                <span className="truncate font-medium">{room.name}</span>
                {room.lastMessage && (
                  <span className="truncate text-sm text-muted-foreground">
                    {room.lastMessage.senderNickname}:{" "}
                    {hiddenNotice(room.lastMessage) ?? room.lastMessage.text}
                  </span>
                )}
                <time dateTime={room.lastActiveAt} className="text-xs text-muted-foreground">
                  {activityTime(room.lastActiveAt)}
                </time>
              </span>
              <span className="flex shrink-0 items-center gap-3 text-sm text-muted-foreground">
                {room.muted && (
                  <span role="img" aria-label="알림 꺼짐">
                    🔕
                  </span>
                )}
                {room.unreadCount > 0 && (
                  <span
                    role="img"
                    aria-label={`안 읽은 메시지 ${room.unreadCount}개`}
                    className="min-w-5 rounded-full bg-primary px-1.5 py-0.5 text-center text-xs font-medium text-primary-foreground"
                  >
                    {room.unreadCount > 99 ? "99+" : room.unreadCount}
                  </span>
                )}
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
