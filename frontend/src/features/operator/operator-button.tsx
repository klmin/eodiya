import { useActionState } from "react";

import { Button } from "@/components/ui/button";
import type { ActionState } from "@/lib/action-state";

/** 물어보고 하는 일 하나. 끝나면 무엇을 했는지 그 자리에 남긴다. */
export function OperatorButton({
  label,
  question,
  done,
  action,
}: {
  label: string;
  question: string;
  done: string;
  action: () => Promise<ActionState>;
}) {
  const [state, formAction, pending] = useActionState(
    async (prev: ActionState): Promise<ActionState> => (window.confirm(question) ? action() : prev),
    {},
  );
  if (state.done)
    return (
      <span role="status" className="text-sm text-muted-foreground">
        {done}
      </span>
    );
  return (
    <form action={formAction} className="flex items-center gap-2">
      <Button type="submit" size="sm" variant="outline" disabled={pending}>
        {label}
      </Button>
      {state.error && (
        <span role="alert" className="text-sm text-destructive">
          {state.error}
        </span>
      )}
    </form>
  );
}
