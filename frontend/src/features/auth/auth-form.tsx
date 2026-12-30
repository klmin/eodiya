import { useQueryClient } from "@tanstack/react-query";
import { useActionState, useId } from "react";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { meKey } from "@/lib/api/members";

import { type AuthFormState, submitLogin, submitSignUp } from "./actions";

const initialState: AuthFormState = {};

// 성공하면 me 캐시가 채워지고, 화면 이동은 GuestOnly 가 한다
export function AuthForm({ mode }: { mode: "login" | "signup" }) {
  const queryClient = useQueryClient();
  const [state, formAction, pending] = useActionState(
    async (_prev: AuthFormState, formData: FormData) => {
      const result = await (mode === "login" ? submitLogin : submitSignUp)(formData);
      if (result.me) queryClient.setQueryData(meKey, result.me);
      return result;
    },
    initialState,
  );
  const id = useId();
  const isSignUp = mode === "signup";

  return (
    <form action={formAction} className="flex flex-col gap-4">
      <div className="flex flex-col gap-2">
        <Label htmlFor={`${id}-email`}>이메일</Label>
        <Input
          id={`${id}-email`}
          name="email"
          type="email"
          autoComplete="email"
          maxLength={254}
          required
          defaultValue={state.values?.email}
        />
      </div>
      {isSignUp && (
        <div className="flex flex-col gap-2">
          <Label htmlFor={`${id}-nickname`}>닉네임</Label>
          <Input
            id={`${id}-nickname`}
            name="nickname"
            autoComplete="nickname"
            maxLength={20}
            required
            defaultValue={state.values?.nickname}
          />
        </div>
      )}
      <div className="flex flex-col gap-2">
        <Label htmlFor={`${id}-password`}>비밀번호</Label>
        <Input
          id={`${id}-password`}
          name="password"
          type="password"
          autoComplete={isSignUp ? "new-password" : "current-password"}
          minLength={isSignUp ? 8 : undefined}
          required
        />
      </div>
      {state.error && (
        <p role="alert" className="text-sm text-destructive">
          {state.error}
        </p>
      )}
      <Button type="submit" disabled={pending}>
        {pending ? "잠시만요..." : isSignUp ? "가입하고 시작하기" : "로그인"}
      </Button>
    </form>
  );
}
