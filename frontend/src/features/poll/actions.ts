import { type ActionState, toState } from "@/lib/action-state";
import { closePoll, openPoll, vote } from "@/lib/api/rooms";

export function submitPoll(
  roomId: string,
  question: string,
  options: string[],
  /** 이 기기 시간대의 값(datetime-local). 비어 있으면 마감이 없다. */
  closesAt: string,
): Promise<ActionState> {
  return toState(
    openPoll(roomId, {
      question,
      options,
      closesAt: closesAt ? new Date(closesAt).toISOString() : undefined,
    }),
  );
}

/** 열려 있는 투표에 하는 일 */
export type BallotChange = { type: "vote"; choices: number[] } | { type: "close" };

export function submitBallot(
  roomId: string,
  pollId: string,
  change: BallotChange,
): Promise<ActionState> {
  return toState(
    change.type === "vote" ? vote(roomId, pollId, change.choices) : closePoll(roomId, pollId),
  );
}
