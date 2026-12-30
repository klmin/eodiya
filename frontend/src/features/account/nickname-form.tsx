import { useQueryClient } from "@tanstack/react-query";
import { useActionState } from "react";

import { Field, FormError } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { setMe } from "@/features/auth/me-cache";
import { useMe } from "@/features/auth/use-me";

import { type NicknameState, submitNickname } from "./actions";

export function NicknameForm() {
  const me = useMe();
  const queryClient = useQueryClient();
  const [state, formAction, pending] = useActionState(
    async (_prev: NicknameState, formData: FormData) => {
      const result = await submitNickname(formData);
      if (result.me) {
        setMe(queryClient, result.me);
        // 방과 대화에 보이는 이름도 다시 읽는다
        void queryClient.invalidateQueries();
      }
      return result;
    },
    {},
  );
  return (
    <form action={formAction} className="flex flex-col gap-4">
      <Field
        label="닉네임"
        name="nickname"
        autoComplete="nickname"
        maxLength={20}
        defaultValue={state.nickname ?? me.nickname}
      />
      <FormError message={state.error} />
      {state.me && (
        <p role="status" className="text-sm text-muted-foreground">
          닉네임을 바꿨어요.
        </p>
      )}
      <Button type="submit" disabled={pending}>
        {pending ? "잠시만요..." : "닉네임 바꾸기"}
      </Button>
    </form>
  );
}
