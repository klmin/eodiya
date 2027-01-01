import { useQueryClient } from "@tanstack/react-query";
import { type ReactNode, useEffect, useMemo } from "react";

import { More } from "@/components/more";
import { SharedMap } from "@/features/nearby/shared-map";
import { type LiveParticipant, type LiveRoom, sharingKey } from "@/lib/api/live";
import { type Room, roomKeys } from "@/lib/api/rooms";

import type { MapPerson } from "./room-map";
import { SharingControl } from "./sharing-control";
import { useNow } from "./use-now";

export function LiveSection({
  room,
  myId,
  live,
  connected,
  renderAction,
}: {
  room: Room;
  myId: string;
  live: LiveRoom | null;
  connected: boolean;
  /** 나 말고 다른 참여자에게 할 수 있는 일 */
  renderAction?: (participant: Room["participants"][number]) => ReactNode;
}) {
  const now = useNow();
  const queryClient = useQueryClient();

  const members = membersOf(room.participants);
  const liveMembers = live && membersOf(live.participants);
  useEffect(() => {
    // 누가 들어오거나 나갔거나, 내가 다른 기기에서 차단을 바꿨다. 이름은 방 조회에만 있어서 다시 읽는다
    if (liveMembers !== null && liveMembers !== members) {
      void queryClient.invalidateQueries({ queryKey: roomKeys.detail(room.id) });
    }
  }, [liveMembers, members, room.id, queryClient]);

  const liveName = live?.roomName;
  const liveOwnerId = live?.ownerId ?? undefined;
  useEffect(() => {
    // 방장이 이름을 바꿨거나 다른 사람에게 넘겼다
    if (
      (liveName !== undefined && liveName !== room.name) ||
      (liveOwnerId !== undefined && liveOwnerId !== room.ownerId)
    ) {
      void queryClient.invalidateQueries({ queryKey: roomKeys.detail(room.id) });
    }
  }, [liveName, liveOwnerId, room.name, room.ownerId, room.id, queryClient]);

  const liveSharing = live?.sharing;
  useEffect(() => {
    // 도착해서 서버가 껐거나 다른 기기에서 바꿨다. 화면 위의 공유 중 표시도 바로 맞춘다
    if (liveSharing !== undefined) void queryClient.invalidateQueries({ queryKey: sharingKey });
  }, [liveSharing, queryClient]);

  const states = new Map(live?.participants.map((p) => [p.memberId, dropExpired(p, now)]));
  const people = usePeople(room, states);
  const sharing =
    !!live?.sharing && (!live.sharingExpiresAt || now < Date.parse(live.sharingExpiresAt));

  return (
    <>
      <SharingControl roomId={room.id} sharing={sharing} expiresAt={live?.sharingExpiresAt} />
      {sharing && (
        <SharedMap
          roomId={room.id}
          myId={myId}
          myAccuracy={states.get(myId)?.location?.accuracy}
          people={people}
        />
      )}
      <section className="flex flex-col gap-3">
        <h2 className="font-semibold">참여자 {room.participants.length}명</h2>
        {!connected && (
          <p role="status" className="text-sm text-muted-foreground">
            연결하는 중...
          </p>
        )}
        <ul className="flex flex-col divide-y rounded-lg border" aria-label="참여자">
          {room.participants.map((p) => (
            <li key={p.memberId} className="flex flex-col gap-1 p-3">
              <div className="flex items-center justify-between gap-4">
                <span>
                  {p.nickname}
                  {p.memberId === myId && " (나)"}
                  {p.memberId === room.ownerId && (
                    <span className="ml-2 text-xs text-muted-foreground">방장</span>
                  )}
                </span>
                <span className="shrink-0 text-xs text-muted-foreground">
                  {p.blocked ? "차단함" : statusText(states.get(p.memberId), sharing, now)}
                </span>
              </div>
              {p.memberId !== myId && renderAction && (
                <More label={`${p.nickname} 관리`}>{renderAction(p)}</More>
              )}
            </li>
          ))}
        </ul>
      </section>
    </>
  );
}

function membersOf(participants: { memberId: string; blocked: boolean }[]): string {
  return participants.map((p) => `${p.memberId}:${p.blocked}`).join();
}

// 서버의 다음 소식을 기다리지 않고 만료된 위치를 화면에서 지운다
function dropExpired(p: LiveParticipant, now: number): LiveParticipant {
  return p.location && Date.parse(p.location.expiresAt) <= now ? { ...p, location: undefined } : p;
}

// useNow 때문에 매초 다시 그리므로, 위치가 그대로면 같은 배열을 돌려줘 지도를 건드리지 않는다
function usePeople(room: Room, states: Map<string, LiveParticipant>): MapPerson[] {
  const people = room.participants.flatMap(({ memberId, nickname }) => {
    const location = states.get(memberId)?.location;
    if (!location) return [];
    const { latitude, longitude } = location;
    return [{ id: memberId, name: nickname, latitude, longitude }];
  });
  const json = JSON.stringify(people);
  return useMemo(() => JSON.parse(json) as MapPerson[], [json]);
}

function statusText(p: LiveParticipant | undefined, iShare: boolean, now: number): string {
  if (!p?.sharing) return "공유 꺼짐";
  if (!iShare) return "공유 중";
  if (!p.location) return "위치를 기다리는 중";
  const seconds = Math.max(0, Math.floor((now - Date.parse(p.location.receivedAt)) / 1000));
  if (seconds < 60) return "방금 위치 확인";
  return `${Math.floor(seconds / 60)}분 전 위치`;
}
