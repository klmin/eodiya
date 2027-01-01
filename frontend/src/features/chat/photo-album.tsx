import { useInfiniteQuery } from "@tanstack/react-query";

import { LoadError, Loading } from "@/components/query-state";
import { Button } from "@/components/ui/button";
import { listPhotos, photoUrl } from "@/lib/api/messages";

import { sentAtLabel } from "./sent-at-label";

/** 방에서 오간 사진을 최근 것부터 모아 본다. */
export function PhotoAlbum({
  roomId,
  myId,
  version,
  onOpen,
}: {
  roomId: string;
  myId: string;
  /** 달라지면 다시 읽는다. 지운 사진이 남으면 안 된다 */
  version: string;
  /** 대화의 그 자리에서 본다 */
  onOpen: (seq: number) => void;
}) {
  const query = useInfiniteQuery({
    queryKey: ["messages", "photos", roomId, version],
    queryFn: ({ pageParam, signal }) => listPhotos(roomId, pageParam, signal),
    initialPageParam: null as number | null,
    getNextPageParam: (page) => page.nextCursor,
    staleTime: Infinity,
    // 대화 내용이라 닫으면 바로 잊는다
    gcTime: 0,
  });
  if (query.isPending) return <Loading />;
  if (query.error) return <LoadError error={query.error} onRetry={() => void query.refetch()} />;

  const photos = query.data.pages.flatMap((page) => page.messages.toReversed());
  if (photos.length === 0) {
    return (
      <p role="status" className="text-sm text-muted-foreground">
        아직 사진이 없어요.
      </p>
    );
  }
  return (
    <div className="flex max-h-80 flex-col gap-3 overflow-y-auto rounded-lg border p-3">
      <ul aria-label="모은 사진" className="grid grid-cols-3 gap-2">
        {photos.map((photo) => {
          const label = `${photo.senderId === myId ? "내" : photo.senderNickname} 사진, ${sentAtLabel(photo)}`;
          return (
            <li key={photo.seq}>
              <button
                type="button"
                title={label}
                className="block w-full"
                onClick={() => onOpen(photo.seq)}
              >
                <img
                  src={photoUrl(roomId, photo.seq)}
                  alt={label}
                  loading="lazy"
                  className="aspect-square w-full rounded-md bg-muted object-cover"
                />
              </button>
            </li>
          );
        })}
      </ul>
      {query.hasNextPage && (
        <Button
          variant="outline"
          size="sm"
          disabled={query.isFetchingNextPage}
          onClick={() => void query.fetchNextPage()}
        >
          더 보기
        </Button>
      )}
    </div>
  );
}
