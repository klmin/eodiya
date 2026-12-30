import { useQuery } from "@tanstack/react-query";
import { Link, useParams } from "react-router";

import { NotFoundMessage } from "@/components/not-found-message";
import { LoadError, Loading } from "@/components/query-state";
import { useMe } from "@/features/auth/use-me";
import { LiveSection } from "@/features/location/live-section";
import { InviteLink } from "@/features/rooms/invite-link";
import { LeaveRoom } from "@/features/rooms/leave-room";
import { ApiError } from "@/lib/api/client";
import { getRoom, isRoomId, roomKeys } from "@/lib/api/rooms";

export function RoomPage() {
  const { id } = useParams();
  return (
    <main className="mx-auto flex w-full max-w-xl flex-col gap-6 px-4 py-8">
      <Link to="/" className="text-sm text-muted-foreground">
        ← 내 방
      </Link>
      {isRoomId(id) ? <RoomDetail id={id} /> : <NotFoundMessage />}
    </main>
  );
}

function RoomDetail({ id }: { id: string }) {
  const me = useMe();
  const { data, isPending, error, refetch } = useQuery({
    queryKey: roomKeys.detail(id),
    queryFn: ({ signal }) => getRoom(id, signal),
  });
  if (isPending) return <Loading />;
  if (error instanceof ApiError && error.status === 404) return <NotFoundMessage />;
  if (error) return <LoadError error={error} onRetry={() => void refetch()} />;

  const isOwner = data.ownerId === me.id;
  return (
    <>
      <h1 className="text-2xl font-semibold">{data.name}</h1>
      <InviteLink room={data} isOwner={isOwner} />
      <LiveSection key={data.id} room={data} myId={me.id} />
      <LeaveRoom room={data} isOwner={isOwner} />
    </>
  );
}
