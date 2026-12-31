import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useNavigate } from "react-router";

import { FormError } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { setMe } from "@/features/auth/me-cache";
import { forgetPush } from "@/features/push/browser-push";
import { errorMessage } from "@/lib/api/client";
import { withdraw } from "@/lib/api/members";

export function WithdrawForm() {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const { mutate, isPending, error } = useMutation({
    mutationFn: withdraw,
    onSuccess: async () => {
      // 다음에 로그인하는 사람이 이 화면으로 돌아오지 않게 먼저 옮긴다
      await navigate("/");
      setMe(queryClient, null);
      forgetPush().catch(() => {});
    },
  });
  return (
    <div className="flex flex-col gap-4">
      <p className="text-sm text-muted-foreground">
        모든 방에서 나가고 위치 공유가 꺼져요. 닉네임은 지워지고, 보낸 메시지는 방에 “탈퇴한 회원”
        이름으로 남아요. 지우고 싶은 메시지는 탈퇴하기 전에 방에서 지워 주세요.
      </p>
      <p className="text-sm text-muted-foreground">
        로그인에 쓴 계정은 다른 서비스에서도 쓰기 때문에 그대로 남아요. 다시 로그인하면 새 회원으로
        시작해요.
      </p>
      <FormError message={error ? errorMessage(error) : undefined} />
      <Button
        variant="destructive"
        disabled={isPending}
        onClick={() => {
          if (window.confirm("탈퇴하면 되돌릴 수 없어요. 탈퇴할까요?")) mutate();
        }}
      >
        {isPending ? "잠시만요..." : "탈퇴하기"}
      </Button>
    </div>
  );
}
