import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { getPushKey } from "@/lib/api/push";

import { disablePush, enablePush, getPushStatus, type PushStatus } from "./browser-push";

const HINTS: Partial<Record<PushStatus, string>> = {
  denied: "브라우저 설정에서 이 사이트의 알림을 허용해 주세요.",
  "needs-install": "아이폰은 공유 버튼에서 홈 화면에 추가하면 알림을 받을 수 있어요.",
};
const pushKey = ["push"] as const;

/** 이 기기의 새 메시지 알림. 서버나 브라우저가 지원하지 않으면 보이지 않는다. */
export function PushToggle({ memberId }: { memberId: string }) {
  const queryClient = useQueryClient();
  const { data } = useQuery({
    queryKey: pushKey,
    queryFn: async ({ signal }) => ({
      publicKey: await getPushKey(signal),
      status: await getPushStatus(),
    }),
  });
  const { mutate, isPending, error } = useMutation({
    mutationFn: async () => {
      if (!data?.publicKey) return;
      await (data.status === "on" ? disablePush() : enablePush(data.publicKey, memberId));
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: pushKey }),
  });
  if (!data?.publicKey || data.status === "unsupported") return null;

  const hint = HINTS[data.status];
  return (
    <section aria-label="새 메시지 알림" className="flex flex-col gap-2 rounded-lg border p-4">
      <div className="flex items-center justify-between gap-4 text-sm">
        <span>🔔 이 기기에서 새 메시지 알림 받기</span>
        {!hint && (
          <Button size="sm" variant="outline" disabled={isPending} onClick={() => mutate()}>
            {data.status === "on" ? "끄기" : "켜기"}
          </Button>
        )}
      </div>
      {hint && <p className="text-xs text-muted-foreground">{hint}</p>}
      {error && (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(error, "알림을 바꾸지 못했습니다. 잠시 후 다시 시도해 주세요.")}
        </p>
      )}
    </section>
  );
}
