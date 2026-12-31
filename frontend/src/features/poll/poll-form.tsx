import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { errorMessage } from "@/lib/api/client";
import { openPoll, roomKeys } from "@/lib/api/rooms";

const MIN_OPTIONS = 2;
const MAX_OPTIONS = 10;

export function PollForm({ roomId, onClose }: { roomId: string; onClose: () => void }) {
  const queryClient = useQueryClient();
  const [question, setQuestion] = useState("");
  const [options, setOptions] = useState<string[]>(Array(MIN_OPTIONS).fill(""));
  const filled = options.map((option) => option.trim()).filter(Boolean);
  const ready = question.trim() !== "" && filled.length >= MIN_OPTIONS;
  const { mutate, isPending, error } = useMutation({
    mutationFn: () => openPoll(roomId, { question: question.trim(), options: filled }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: roomKeys.poll(roomId) });
      onClose();
    },
  });

  return (
    <form
      className="flex flex-col gap-3"
      onSubmit={(event) => {
        event.preventDefault();
        if (ready && !isPending) mutate();
      }}
    >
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
      <div className="flex gap-2">
        <Button type="submit" size="sm" disabled={isPending || !ready}>
          열기
        </Button>
        <Button type="button" size="sm" variant="outline" disabled={isPending} onClick={onClose}>
          닫기
        </Button>
      </div>
      {error && (
        <p role="alert" className="text-destructive">
          {errorMessage(error)}
        </p>
      )}
    </form>
  );
}
