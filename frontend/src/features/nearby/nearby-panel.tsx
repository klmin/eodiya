import type { UseQueryResult } from "@tanstack/react-query";

import { LoadError, Loading } from "@/components/query-state";
import { Button } from "@/components/ui/button";
import type { Destination } from "@/lib/api/live";
import type { Nearby, Place, PlaceCategory, Weather } from "@/lib/api/nearby";

const CATEGORIES: { value: PlaceCategory; label: string }[] = [
  { value: "FOOD", label: "맛집" },
  { value: "CAFE", label: "카페" },
  { value: "SUBWAY", label: "지하철역" },
];

const CONDITIONS: Record<Weather["condition"], string> = {
  CLEAR: "☀️ 맑음",
  CLOUDY: "☁️ 흐림",
  FOG: "🌫️ 안개",
  RAIN: "🌧️ 비",
  SNOW: "🌨️ 눈",
  THUNDERSTORM: "⛈️ 뇌우",
};

export function NearbyPanel({
  category,
  onCategoryChange,
  query: { error, isFetching, isPlaceholderData, refetch },
  nearby,
  onDestination,
}: {
  category: PlaceCategory;
  onCategoryChange: (category: PlaceCategory) => void;
  query: UseQueryResult<Nearby>;
  /** 지금 지도에 보이는 사람들로 구한 결과 */
  nearby: Nearby | undefined;
  /** 이 장소에 도착하면 방에 알린다 */
  onDestination: OnDestination;
}) {
  return (
    <div className="flex flex-col gap-3 rounded-lg border p-4">
      <div className="flex items-center justify-between gap-2">
        <h2 className="font-semibold">
          {nearby && nearby.peopleCount > 1 ? `${nearby.peopleCount}명의 중간 지점` : "주변"}
        </h2>
        <Button variant="ghost" size="sm" disabled={isFetching} onClick={() => void refetch()}>
          다시 찾기
        </Button>
      </div>
      <div role="group" aria-label="장소 종류" className="flex gap-2">
        {CATEGORIES.map(({ value, label }) => (
          <Button
            key={value}
            size="sm"
            variant={value === category ? "default" : "outline"}
            aria-pressed={value === category}
            onClick={() => onCategoryChange(value)}
          >
            {label}
          </Button>
        ))}
      </div>
      {error ? (
        <LoadError error={error} onRetry={() => void refetch()} />
      ) : isPlaceholderData || (!nearby && isFetching) ? (
        <Loading />
      ) : nearby ? (
        <NearbyResult nearby={nearby} onDestination={onDestination} />
      ) : (
        <p className="text-sm text-muted-foreground">
          공유 중인 사람이 바뀌었어요. 다시 찾아 주세요.
        </p>
      )}
    </div>
  );
}

type OnDestination = (point: Destination) => void;

function NearbyResult({ nearby, onDestination }: { nearby: Nearby; onDestination: OnDestination }) {
  const { weather, places } = nearby;
  return (
    <>
      {weather && (
        <p className="text-sm">
          {CONDITIONS[weather.condition]} {Math.round(weather.temperature)}° (체감{" "}
          {Math.round(weather.feelsLike)}°) · 비나 눈 올 확률 {weather.rainChance}%{" "}
          <ExternalLink
            href="https://open-meteo.com/"
            className="text-xs text-muted-foreground underline"
          >
            Open-Meteo
          </ExternalLink>
        </p>
      )}
      {!places ? (
        <p className="text-sm text-muted-foreground">지금은 장소를 찾을 수 없어요.</p>
      ) : places.length === 0 ? (
        <p className="text-sm text-muted-foreground">1km 안에 찾은 곳이 없어요.</p>
      ) : (
        <ul aria-label="주변 장소" className="flex max-h-80 flex-col divide-y overflow-y-auto">
          {places.map((place) => (
            <PlaceItem key={place.url} place={place} onDestination={onDestination} />
          ))}
        </ul>
      )}
    </>
  );
}

function PlaceItem({ place, onDestination }: { place: Place; onDestination: OnDestination }) {
  // 출발지는 카카오맵이 각자의 현재 위치로 정한다. 대중교통 경로도 거기서 본다
  const target = [place.name, place.latitude, place.longitude].map(encodeURIComponent).join();
  return (
    <li className="flex items-center justify-between gap-3 py-2 text-sm">
      <div className="min-w-0">
        <ExternalLink href={place.url} className="font-medium hover:underline">
          {place.name}
        </ExternalLink>
        <p className="truncate text-xs text-muted-foreground">
          {place.category} · {place.distance}m · {place.address}
        </p>
      </div>
      <Button
        variant="link"
        size="sm"
        className="ml-auto h-auto shrink-0 p-0 text-xs"
        onClick={() => onDestination({ latitude: place.latitude, longitude: place.longitude })}
      >
        목적지로
      </Button>
      <ExternalLink
        href={`https://map.kakao.com/link/to/${target}`}
        className="shrink-0 text-xs underline"
      >
        길찾기
      </ExternalLink>
    </li>
  );
}

function ExternalLink(props: { href: string; className: string; children: React.ReactNode }) {
  return <a target="_blank" rel="noreferrer" {...props} />;
}
