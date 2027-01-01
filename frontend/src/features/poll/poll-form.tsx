import { useQueryClient } from "@tanstack/react-query";
import { useActionState, useState } from "react";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import type { ActionState } from "@/lib/action-state";
import { roomKeys } from "@/lib/api/rooms";

import { submitPoll } from "./actions";

const MIN_OPTIONS = 2;
const MAX_OPTIONS = 10;

export function PollForm({ roomId, onClose }: { roomId: string; onClose: () => void }) {
  const queryClient = useQueryClient();
  const [question, setQuestion] = useState("");
  const [options, setOptions] = useState<string[]>(Array(MIN_OPTIONS).fill(""));
  const [closesAt, setClosesAt] = useState("");
  const filled = options.map((option) => option.trim()).filter(Boolean);
  const ready = question.trim() !== "" && filled.length >= MIN_OPTIONS;
  const [state, formAction, pending] = useActionState(async (): Promise<ActionState> => {
    const result = await submitPoll(roomId, question.trim(), filled, closesAt);
    if (result.done) {
      await queryClient.invalidateQueries({ queryKey: roomKeys.poll(roomId) });
      onClose();
    }
    return result;
  }, {});

  return (
    <form action={formAction} className="flex flex-col gap-3">
      <Input
        aria-label="물어볼 말"
        placeholder="물어볼 말 (예: 토요일에 어디서 볼까요?)"
        maxLength={100}
        required
        value={question}
        onChange={(event) => setQuestion(event.target.value)}
      />
      {options.map((option, index) => (
        <Input
          key={index}
          aria-label={`고를 것 ${index + 1}`}
          placeholder={`고를 것 ${index + 1}`}
          maxLength={50}
          value={option}
          onChange={(event) => setOptions(options.with(index, event.target.value))}
        />
      ))}
      {options.length < MAX_OPTIONS && (
        <Button
          type="button"
          size="sm"
          variant="ghost"
          className="self-start"
          onClick={() => setOptions([...options, ""])}
        >
          고를 것 더하기
        </Button>
      )}
      <label className="flex flex-col gap-1">
        <span>마감 시각</span>
        <Input
          type="datetime-local"
          value={closesAt}
          onChange={(event) => setClosesAt(event.target.value)}
        />
        <span className="text-xs text-muted-foreground">
          때가 되면 결과가 대화에 남아요. 비워 두면 누군가 마칠 때까지 이어져요.
        </span>
      </label>
      <div className="flex gap-2">
        <Button type="submit" size="sm" disabled={pending || !ready}>
          열기
        </Button>
        <Button type="button" size="sm" variant="outline" disabled={pending} onClick={onClose}>
          닫기
        </Button>
      </div>
      {state.error && (
        <p role="alert" className="text-destructive">
          {state.error}
        </p>
      )}
    </form>
  );
}
