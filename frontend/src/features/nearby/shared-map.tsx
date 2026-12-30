import { useQuery } from "@tanstack/react-query";
import { lazy, Suspense, useMemo, useState } from "react";

import { Button } from "@/components/ui/button";
import type { MapPerson } from "@/features/location/room-map";
import { getNearby, type PlaceCategory } from "@/lib/api/nearby";

import { NearbyPanel } from "./nearby-panel";

// 지도 라이브러리가 커서 위치를 볼 때만 받는다
const RoomMap = lazy(() => import("@/features/location/room-map"));

/** 공유를 켠 동안의 지도와 중간 지점. 공유를 끄면 통째로 사라져 찾은 결과도 남지 않는다. */
export function SharedMap({ roomId, people }: { roomId: string; people: MapPerson[] }) {
  // null 이면 아직 찾지 않았다. 위치가 밖의 서비스로 가므로 직접 누를 때만 찾는다
  const [category, setCategory] = useState<PlaceCategory | null>(null);
  // 누가 공유를 끄면 그 사람 위치로 구한 결과를 버리고 새로 찾는다
  const ids = people.map((p) => p.id).join();
  const nearby = useQuery({
    queryKey: ["nearby", roomId, category, ids],
    queryFn: ({ signal }) => getNearby(roomId, category!, signal),
    enabled: category !== null && people.length > 0,
    refetchOnWindowFocus: false,
    staleTime: Infinity,
    gcTime: 0,
    retry: false,
  });

  const { latitude, longitude, peopleCount } = nearby.data ?? {};
  const markers = useMemo(
    () =>
      latitude !== undefined && longitude !== undefined && peopleCount! > 1
        ? [...people, { id: "midpoint", name: "🎯 중간", latitude, longitude }]
        : people,
    [people, latitude, longitude, peopleCount],
  );

  return (
    <div className="flex flex-col gap-3">
      <Suspense fallback={<div className="h-80 rounded-lg border" />}>
        <RoomMap people={markers} />
      </Suspense>
      {category === null ? (
        <Button
          variant="outline"
          disabled={people.length === 0}
          onClick={() => setCategory("FOOD")}
        >
          {people.length > 1 ? "중간 지점 찾기" : "내 주변 찾기"}
        </Button>
      ) : (
        <NearbyPanel category={category} onCategoryChange={setCategory} nearby={nearby} />
      )}
    </div>
  );
}
