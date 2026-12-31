import { useActionState } from "react";

import { Field, FormError } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { useMe } from "@/features/auth/use-me";

import { type PasswordState, submitPassword } from "./actions";

export function PasswordForm() {
  const me = useMe();
  const [state, formAction, pending] = useActionState(
    (_prev: PasswordState, formData: FormData) => submitPassword(formData),
    {},
  );
  return (
    <form action={formAction} className="flex flex-col gap-4">
      {/* 비밀번호 관리자가 어느 계정의 것인지 알고 새 비밀번호로 바꿔 저장한다 */}
      <input type="email" autoComplete="username" value={me.email} readOnly hidden />
      <Field
        label="지금 비밀번호"
        name="currentPassword"
        type="password"
        autoComplete="current-password"
      />
      <Field
        label="새 비밀번호"
        name="newPassword"
        type="password"
        autoComplete="new-password"
        minLength={8}
      />
      <FormError message={state.error} />
      {state.done && (
        <p role="status" className="text-sm text-muted-foreground">
          비밀번호를 바꿨어요. 다른 기기는 모두 로그아웃했어요.
        </p>
      )}
      <Button type="submit" disabled={pending}>
        {pending ? "잠시만요..." : "비밀번호 바꾸기"}
      </Button>
    </form>
  );
}
