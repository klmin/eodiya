import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";

export function Loading() {
  return <p className="p-4 text-sm text-muted-foreground">불러오는 중...</p>;
}

export function LoadError({ error, onRetry }: { error: unknown; onRetry: () => void }) {
  return (
    <div role="alert" className="flex flex-col items-start gap-2 p-4 text-sm">
      <p className="text-destructive">{errorMessage(error)}</p>
      <Button variant="outline" size="sm" onClick={onRetry}>
        다시 시도
      </Button>
    </div>
  );
}
