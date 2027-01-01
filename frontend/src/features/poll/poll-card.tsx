import { useQuery, useQueryClient } from "@tanstack/react-query";
import { startTransition, useActionState, useEffect, useState } from "react";

import { Button } from "@/components/ui/button";
import type { ActionState } from "@/lib/action-state";
import { errorMessage } from "@/lib/api/client";
import type { LiveRoom } from "@/lib/api/live";
import { useNow } from "@/features/location/use-now";
import { timeText } from "@/lib/local-time";
import { getPoll, type Poll, type Room, roomKeys } from "@/lib/api/rooms";

import { type BallotChange, submitBallot } from "./actions";
import { PollForm } from "./poll-form";

// 고르는 것은 방에 말하지 않아 신호가 없다. 투표하는 동안에만 다시 읽는다
const REFRESH_MS = 10_000;
// 마친 투표는 하루 뒤 사라지는데 방에 메시지가 남지 않는다 (ADR 0044)
const CLOSED_REFRESH_MS = 600_000;

/** 방에서 하고 있는 투표. 마치면 결과가 대화에 남고, 여기에도 하루 동안 보인다. */
export function PollCard({
  room,
  myId,
  live,
  onPlace,
}: {
  room: Room;
  myId: string;
  live: LiveRoom | null;
  /** 결과에서 고른 것을 약속 장소로 쓴다 */
  onPlace: (place: string) => void;
}) {
  const queryClient = useQueryClient();
  const [opening, setOpening] = useState(false);
  const { data, error } = useQuery({
    queryKey: roomKeys.poll(room.id),
    queryFn: ({ signal }) => getPoll(room.id, signal),
    refetchInterval: ({ state }) =>
      state.data ? (state.data.closed ? CLOSED_REFRESH_MS : REFRESH_MS) : false,
  });

  const latestMessageSeq = live?.latestMessageSeq;
  useEffect(() => {
    // 투표를 열거나 마치면 방에 메시지가 남는다
    if (latestMessageSeq !== undefined) {
      void queryClient.invalidateQueries({ queryKey: roomKeys.poll(room.id) });
    }
  }, [latestMessageSeq, room.id, queryClient]);

  if (data === undefined && !error) return null;
  return (
    <section aria-label="투표" className="flex flex-col gap-3 rounded-lg border p-4 text-sm">
      {data && !data.closed ? (
        <Ballot key={data.id} room={room} myId={myId} poll={data} />
      ) : opening ? (
        <PollForm roomId={room.id} onClose={() => setOpening(false)} />
      ) : data ? (
        <Result poll={data} onPlace={onPlace} onOpen={() => setOpening(true)} />
      ) : data === null ? (
        <div className="flex items-center justify-between gap-4">
          <p>어디로 갈지, 언제 볼지 골라 볼까요?</p>
          <Button size="sm" variant="outline" onClick={() => setOpening(true)}>
            투표 열기
          </Button>
        </div>
      ) : null}
      {error && (
        <p role="alert" className="text-destructive">
          {errorMessage(error)}
        </p>
      )}
    </section>
  );
}

function Result({
  poll,
  onPlace,
  onOpen,
}: {
  poll: Poll;
  onPlace: (place: string) => void;
  onOpen: () => void;
}) {
  const most = Math.max(...poll.options.map(({ memberIds }) => memberIds.length));
  return (
    <>
      <p className="font-medium wrap-anywhere">🗳️ {poll.question}</p>
      <ul aria-label="투표 결과" className="flex flex-col gap-2">
        {[...poll.options]
          .sort((a, b) => b.memberIds.length - a.memberIds.length)
          .map(({ text, memberIds }) => (
            <li key={text} className="flex items-center justify-between gap-4">
              <span className="min-w-0 wrap-anywhere">
                {text} <span className="text-muted-foreground">{memberIds.length}명</span>
              </span>
              {most > 0 && memberIds.length === most && (
                <Button
                  size="sm"
                  variant="outline"
                  aria-label={`${text} 약속 장소로`}
                  onClick={() => onPlace(text)}
                >
                  약속 장소로
                </Button>
              )}
            </li>
          ))}
      </ul>
      <Button size="sm" variant="ghost" className="self-start" onClick={onOpen}>
        새 투표 열기
      </Button>
    </>
  );
}

function Ballot({ room, myId, poll }: { room: Room; myId: string; poll: Poll }) {
  const queryClient = useQueryClient();
  const [state, dispatch, busy] = useActionState(
    async (_prev: ActionState, change: BallotChange): Promise<ActionState> => {
      const result = await submitBallot(room.id, poll.id, change);
      // 실패했어도 그사이 마쳤거나 응답만 받지 못했을 수 있어 다시 읽는다
      await queryClient.invalidateQueries({ queryKey: roomKeys.poll(room.id) });
      return result;
    },
    {},
  );
  const now = useNow();
  const due = poll.closesAt !== undefined && Date.parse(poll.closesAt) <= now;
  const change = (change: BallotChange) => startTransition(() => dispatch(change));
  const mine = poll.options.flatMap(({ memberIds }, index) =>
    memberIds.includes(myId) ? [index] : [],
  );
  const toggle = (index: number) =>
    mine.includes(index) ? mine.filter((it) => it !== index) : [...mine, index];

  return (
    <>
      <p className="font-medium wrap-anywhere">🗳️ {poll.question}</p>
      <p className="text-xs text-muted-foreground">
        여러 개를 골라도 돼요.
        {poll.closesAt &&
          (due ? " 마감됐어요. 곧 결과가 나와요." : ` ${timeText(poll.closesAt)} 마감`)}
      </p>
      <ul className="flex flex-col gap-2">
        {poll.options.map(({ text, memberIds }, index) => (
          <li key={text}>
            <label className="flex items-start gap-2">
              <input
                type="checkbox"
                className="mt-1 accent-primary"
                checked={mine.includes(index)}
                disabled={busy || due}
                onChange={() => change({ type: "vote", choices: toggle(index) })}
              />
              <span className="min-w-0 flex-1 wrap-anywhere">
                {text} <span className="text-muted-foreground">{memberIds.length}명</span>
                {memberIds.length > 0 && (
                  <span className="block text-xs text-muted-foreground">
                    {room.participants
                      .filter((p) => memberIds.includes(p.memberId))
                      .map((p) => p.nickname)
                      .join(", ")}
                  </span>
                )}
              </span>
            </label>
          </li>
        ))}
      </ul>
      <Button
        size="sm"
        variant="outline"
        className="self-start"
        disabled={busy}
        onClick={() => {
          if (window.confirm("투표를 마칠까요? 결과를 대화에 남기고, 더는 고를 수 없어요.")) {
            change({ type: "close" });
          }
        }}
      >
        투표 마치기
      </Button>
      {state.error && (
        <p role="alert" className="text-destructive">
          {state.error}
        </p>
      )}
    </>
  );
}
