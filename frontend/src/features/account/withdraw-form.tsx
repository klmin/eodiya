import { useQueryClient } from "@tanstack/react-query";
import { useActionState } from "react";
import { useNavigate } from "react-router";

import { Field, FormError } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { setMe } from "@/features/auth/me-cache";
import { forgetPush } from "@/features/push/browser-push";

import { submitWithdraw, type WithdrawState } from "./actions";

export function WithdrawForm() {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const [state, formAction, pending] = useActionState(
    async (prev: WithdrawState, formData: FormData) => {
      if (!window.confirm("탈퇴하면 되돌릴 수 없어요. 탈퇴할까요?")) return prev;
      const result = await submitWithdraw(formData);
      if (result.done) {
        // 다음에 가입하는 사람이 이 화면으로 돌아오지 않게 먼저 옮긴다
        await navigate("/");
        setMe(queryClient, null);
        forgetPush().catch(() => {});
      }
      return result;
    },
    {},
  );
  return (
    <form action={formAction} className="flex flex-col gap-4">
      <p className="text-sm text-muted-foreground">
        모든 방에서 나가고 위치 공유가 꺼져요. 이메일과 닉네임은 지워지고, 보낸 메시지는 방에
        “탈퇴한 회원” 이름으로 남아요. 지우고 싶은 메시지는 탈퇴하기 전에 방에서 지워 주세요.
      </p>
      <Field label="비밀번호" name="password" type="password" autoComplete="current-password" />
      <FormError message={state.error} />
      <Button type="submit" variant="destructive" disabled={pending}>
        {pending ? "잠시만요..." : "탈퇴하기"}
      </Button>
    </form>
  );
}
