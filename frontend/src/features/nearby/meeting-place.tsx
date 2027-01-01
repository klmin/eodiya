import { useMutation, useQuery } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import type { Destination } from "@/lib/api/live";
import { type Place, searchPlaces } from "@/lib/api/nearby";
import { getAppointment, roomKeys } from "@/lib/api/rooms";

type Props = { roomId: string; onDestination: (point: Destination) => void };

/** 약속 장소를 내 목적지로 정한다. 약속의 장소는 사람이 쓴 글이라, 찾은 곳 가운데 본인이 고른다. */
export function MeetingPlace({ roomId, onDestination }: Props) {
  const { data } = useQuery({
    queryKey: roomKeys.appointment(roomId),
    queryFn: ({ signal }) => getAppointment(roomId, signal),
  });
  // 그사이 장소가 바뀌면 앞의 장소로 찾은 것을 버린다
  return data ? (
    <Search key={data.place} roomId={roomId} name={data.place} onDestination={onDestination} />
  ) : null;
}

function Search({ roomId, name, onDestination }: Props & { name: string }) {
  const { mutate, data, isPending, isSuccess, error } = useMutation({
    mutationFn: () => searchPlaces(roomId, name),
  });
  return (
    <section
      aria-label="약속 장소로 정하기"
      className="flex flex-col gap-2 rounded-lg border p-4 text-sm"
    >
      <div className="flex items-center justify-between gap-4">
        <p className="min-w-0 wrap-anywhere">약속 장소: {name}</p>
        <Button size="sm" variant="outline" disabled={isPending} onClick={() => mutate()}>
          목적지로 찾기
        </Button>
      </div>
      {error ? (
        <p role="alert" className="text-destructive">
          {errorMessage(error)}
        </p>
      ) : (
        isSuccess && <Found places={data} onDestination={onDestination} />
      )}
    </section>
  );
}

function Found({
  places,
  onDestination,
}: {
  places: Place[] | null;
  onDestination: Props["onDestination"];
}) {
  if (!places?.length) {
    return (
      <p role="status" className="text-muted-foreground">
        {places ? "이름이 맞는 곳을 찾지 못했어요." : "지금은 장소를 찾을 수 없어요."} 위에서 목적지
        정하기를 눌러 지도에서 골라 주세요.
      </p>
    );
  }
  return (
    <ul aria-label="찾은 장소" className="flex flex-col divide-y">
      {places.map(({ url, name, address, latitude, longitude }) => (
        <li key={url} className="flex items-center justify-between gap-3 py-2">
          <div className="min-w-0">
            <p className="font-medium">{name}</p>
            <p className="truncate text-xs text-muted-foreground">{address}</p>
          </div>
          <Button
            size="sm"
            variant="outline"
            aria-label={`${name} 목적지로`}
            onClick={() => onDestination({ latitude, longitude })}
          >
            여기로
          </Button>
        </li>
      ))}
    </ul>
  );
}
