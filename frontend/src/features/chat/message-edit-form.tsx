import { useActionState, useState } from "react";

import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import type { ActionState } from "@/lib/action-state";

/** 서버가 받아 주는 시간. 지나면 고치기 버튼을 감춘다 */
export const EDITABLE_MS = 15 * 60_000;

export function MessageEditForm({
  text,
  onSave,
  onClose,
}: {
  text: string;
  onSave: (text: string) => Promise<ActionState>;
  onClose: () => void;
}) {
  const [changed, setChanged] = useState(text);
  const [state, formAction, pending] = useActionState(async (): Promise<ActionState> => {
    const result = await onSave(changed.trim());
    if (result.done) onClose();
    return result;
  }, {});
  const ready = changed.trim() !== "" && changed.trim() !== text;

  return (
    <form action={formAction} className="flex w-full max-w-[85%] flex-col gap-2">
      <Textarea
        aria-label="고칠 글"
        autoFocus
        maxLength={1000}
        value={changed}
        onChange={(event) => setChanged(event.target.value)}
      />
      <div className="flex justify-end gap-2">
        <Button type="button" size="sm" variant="outline" disabled={pending} onClick={onClose}>
          그만두기
        </Button>
        <Button type="submit" size="sm" disabled={pending || !ready}>
          고치기
        </Button>
      </div>
      {state.error && (
        <p role="alert" className="text-sm text-destructive">
          {state.error}
        </p>
      )}
    </form>
  );
}
