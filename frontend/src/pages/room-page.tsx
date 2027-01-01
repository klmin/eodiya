import { useQuery } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { Link, useParams } from "react-router";

import { NotFoundMessage } from "@/components/not-found-message";
import { LoadError, Loading } from "@/components/query-state";
import { Button } from "@/components/ui/button";
import { AppointmentCard } from "@/features/appointment/appointment-card";
import { useMe } from "@/features/auth/use-me";
import { BlockButton } from "@/features/blocks/block-button";
import { ChatSection } from "@/features/chat/chat-section";
import { LiveSection } from "@/features/location/live-section";
import { useLiveRoom } from "@/features/location/use-live-room";
import { PollCard } from "@/features/poll/poll-card";
import { ReportForm } from "@/features/report/report-form";
import { HandOver } from "@/features/rooms/hand-over";
import { InviteLink } from "@/features/rooms/invite-link";
import { LeaveRoom } from "@/features/rooms/leave-room";
import { MuteToggle } from "@/features/rooms/mute-toggle";
import { RemoveParticipant } from "@/features/rooms/remove-participant";
import { RoomTitle } from "@/features/rooms/room-title";
import { ApiError } from "@/lib/api/client";
import { getRoom, isRoomId, type Room, roomKeys } from "@/lib/api/rooms";

export function RoomPage() {
  const { id } = useParams();
  return (
    <main className="mx-auto flex w-full max-w-xl flex-col gap-6 px-4 py-8 lg:max-w-5xl">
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
      <RoomTitle room={data} isOwner={isOwner} />
      <InviteLink room={data} isOwner={isOwner} />
      <LiveRoomContent key={data.id} room={data} myId={me.id} />
      <MuteToggle room={data} />
      <LeaveRoom room={data} isOwner={isOwner} />
    </>
  );
}

// 위치와 대화가 연결 하나를 같이 쓴다
function LiveRoomContent({ room, myId }: { room: Room; myId: string }) {
  const { live, connected } = useLiveRoom(room.id);
  // 투표 결과에서 고른 약속 장소
  const [place, setPlace] = useState<string | null>(null);
  const chat = useRef<HTMLDivElement>(null);
  const [reported, setReported] = useState<{ memberId: string; nickname: string } | null>(null);
  // 차단이 바뀌면 이미 읽은 대화에서도 가리거나 다시 보여야 하므로 처음부터 읽는다
  const blockedIds = room.participants.filter((p) => p.blocked).map((p) => p.memberId);
  // 차단한 사람은 답을 볼 수 없으니 부를 사람으로 권하지 않는다
  const mentionable = room.participants
    .filter((p) => p.memberId !== myId && !p.blocked)
    .map((p) => p.nickname);
  const nicknames = {
    all: room.participants.map((p) => p.nickname),
    mine: room.participants.find((p) => p.memberId === myId)?.nickname ?? "",
  };
  return (
    <div className="grid grid-cols-1 items-start gap-6 lg:grid-cols-2">
      <div className="flex min-w-0 flex-col gap-6">
        <Button
          size="sm"
          variant="outline"
          className="lg:hidden"
          onClick={() => chat.current?.scrollIntoView({ behavior: "smooth" })}
        >
          대화로 가기 ↓
        </Button>
        <AppointmentCard
          room={room}
          myId={myId}
          live={live}
          place={place}
          onPlaceDone={() => setPlace(null)}
        />
        <PollCard room={room} myId={myId} live={live} onPlace={setPlace} />
        <LiveSection
          room={room}
          myId={myId}
          live={live}
          connected={connected}
          renderAction={(participant) => (
            <>
              <BlockButton {...participant} />
              <Button
                variant="outline"
                size="sm"
                aria-label={`${participant.nickname} 신고`}
                onClick={() => setReported(participant)}
              >
                신고
              </Button>
              {room.ownerId === myId && (
                <>
                  <HandOver roomId={room.id} participant={participant} />
                  <RemoveParticipant roomId={room.id} participant={participant} />
                </>
              )}
            </>
          )}
        />
        {reported && (
          <ReportForm
            key={reported.memberId}
            roomId={room.id}
            target={{ memberId: reported.memberId }}
            nickname={reported.nickname}
            onClose={() => setReported(null)}
          />
        )}
      </div>
      {/* 넓은 화면에서는 지도를 보면서 대화한다 */}
      <div ref={chat} className="min-w-0 scroll-mt-4 lg:sticky lg:top-4">
        <ChatSection
          key={blockedIds.join()}
          roomId={room.id}
          myId={myId}
          mentionable={mentionable}
          nicknames={nicknames}
          live={live}
        />
      </div>
    </div>
  );
}
