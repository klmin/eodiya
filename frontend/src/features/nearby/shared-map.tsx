import { useQuery } from "@tanstack/react-query";
import { lazy, Suspense, useCallback, useMemo, useState } from "react";

import { Button } from "@/components/ui/button";
import { ArrivalEstimate } from "@/features/location/arrival-estimate";
import { DestinationControl } from "@/features/location/destination-control";
import type { MapPerson } from "@/features/location/room-map";
import { useDestination } from "@/features/location/use-destination";
import type { Destination } from "@/lib/api/live";
import { getNearby, type PlaceCategory } from "@/lib/api/nearby";

import { MeetingPlace } from "./meeting-place";
import { NearbyPanel } from "./nearby-panel";

// 지도 라이브러리가 커서 위치를 볼 때만 받는다
const RoomMap = lazy(() => import("@/features/location/room-map"));

/** 공유를 켠 동안의 지도와 중간 지점. 공유를 끄면 통째로 사라져 찾은 결과도 남지 않는다. */
export function SharedMap({
  roomId,
  myId,
  myAccuracy,
  people,
}: {
  roomId: string;
  myId: string;
  /** 내 위치의 오차 반경(m). 내 위치가 없으면 없다 */
  myAccuracy?: number;
  people: MapPerson[];
}) {
  const { destination, change, isPending, error } = useDestination(roomId);
  const [picking, setPicking] = useState(false);
  const pick = useCallback(
    (point: Destination) => {
      setPicking(false);
      change(point);
    },
    [change],
  );
  // null 이면 아직 찾지 않았다. 위치가 밖의 서비스로 가므로 직접 누를 때만 찾는다
  const [category, setCategory] = useState<PlaceCategory | null>(null);
  // 내 위치 없이 구하면 친구의 위치가 그대로 밖으로 나갈 수 있다. 서버도 받지 않는다
  const me = people.find((p) => p.id === myId);
  const located = me !== undefined;
  // 누가 공유를 끄면 그 사람 위치로 구한 결과를 버리고 새로 찾는다
  const ids = people.map((p) => p.id).join();
  const nearby = useQuery({
    queryKey: ["nearby", roomId, category, ids],
    queryFn: ({ signal }) => getNearby(roomId, category!, signal),
    enabled: category !== null && located,
    // 종류만 바꿨을 때는 중간 지점이 그대로다. 지웠다 다시 그리면 지도가 보던 곳을 빼앗긴다
    placeholderData: (previous, query) => (query?.queryKey[3] === ids ? previous : undefined),
    refetchOnWindowFocus: false,
    staleTime: Infinity,
    gcTime: 0,
    retry: false,
  });

  // 연결이 끊긴 사이 들어왔다 나간 사람이 섞였으면 보여 주지 않는다
  const data = nearby.data?.peopleCount === people.length ? nearby.data : undefined;
  const { latitude, longitude, peopleCount } = data ?? {};
  const markers = useMemo(() => {
    const points = [...people];
    if (latitude !== undefined && longitude !== undefined && peopleCount! > 1) {
      points.push({ id: "midpoint", name: "🎯 중간", latitude, longitude });
    }
    if (destination) {
      points.push({ id: "destination", name: "🏁 목적지", quiet: true, ...destination });
    }
    return points;
  }, [people, latitude, longitude, peopleCount, destination]);

  return (
    <div className="flex flex-col gap-3">
      <Suspense fallback={<div className="h-80 rounded-lg border" />}>
        <RoomMap people={markers} onPick={picking ? pick : undefined} />
      </Suspense>
      <DestinationControl
        chosen={destination !== null}
        picking={picking}
        isPending={isPending}
        error={error}
        onPickingChange={setPicking}
        onClear={() => change(null)}
      />
      {!destination && !picking && <MeetingPlace roomId={roomId} onDestination={pick} />}
      {destination && me && myAccuracy !== undefined && (
        <ArrivalEstimate
          roomId={roomId}
          from={me}
          accuracy={myAccuracy}
          destination={destination}
        />
      )}
      {category === null || !located ? (
        <Button variant="outline" disabled={!located} onClick={() => setCategory("FOOD")}>
          {!located
            ? "내 위치를 기다리는 중..."
            : people.length > 1
              ? "중간 지점 찾기"
              : "내 주변 찾기"}
        </Button>
      ) : (
        <NearbyPanel
          category={category}
          onCategoryChange={setCategory}
          query={nearby}
          nearby={data}
          onDestination={pick}
        />
      )}
    </div>
  );
}
