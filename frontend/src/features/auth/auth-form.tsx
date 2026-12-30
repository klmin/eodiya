import { useQueryClient } from "@tanstack/react-query";
import { type ComponentProps, useActionState, useId } from "react";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";

import {
  type AuthFormState,
  type EmailCodeState,
  submitEmailCode,
  submitLogin,
  submitResetPassword,
  submitSignUp,
} from "./actions";
import { setMe } from "./me-cache";

export type AuthMode = "login" | "signup" | "reset";

const FORMS = {
  login: { submit: submitLogin, button: "로그인", password: "비밀번호" },
  signup: { submit: submitSignUp, button: "가입하고 시작하기", password: "비밀번호" },
  reset: { submit: submitResetPassword, button: "비밀번호 바꾸기", password: "새 비밀번호" },
} as const;

// 가입과 비밀번호 재설정은 메일로 받은 코드로 이메일 주인인지 먼저 확인한다
export function AuthForm({ mode }: { mode: AuthMode }) {
  return mode === "login" ? <CredentialsForm mode={mode} /> : <EmailCodeFlow mode={mode} />;
}

function EmailCodeFlow({ mode }: { mode: "signup" | "reset" }) {
  const [state, formAction, pending] = useActionState<EmailCodeState, FormData | null>(
    async (_prev, formData) =>
      formData ? submitEmailCode(mode === "signup" ? "SIGN_UP" : "RESET_PASSWORD", formData) : {},
    {},
  );

  if (state.step === "code") {
    return (
      <div className="flex flex-col gap-4">
        <p role="status" className="text-sm text-muted-foreground">
          {state.sent && `${state.email} 로 메일을 보냈어요. `}메일에 있는 8자리 코드를 10분 안에
          입력해 주세요. 보이지 않으면 스팸함도 확인해 주세요.
        </p>
        <CredentialsForm mode={mode} email={state.email} />
        <form action={() => formAction(null)}>
          <Button type="submit" variant="ghost" size="sm" className="w-full">
            코드를 다시 받거나 이메일 바꾸기
          </Button>
        </form>
      </div>
    );
  }
  return (
    <form action={formAction} className="flex flex-col gap-4">
      <EmailField defaultValue={state.email} />
      <FormError message={state.error} />
      <Button type="submit" disabled={pending}>
        {pending ? "잠시만요..." : "인증 코드 받기"}
      </Button>
      <Button
        type="submit"
        name="received"
        value="true"
        variant="ghost"
        size="sm"
        disabled={pending}
      >
        이미 코드를 받았어요
      </Button>
    </form>
  );
}

// 성공하면 me 캐시가 채워지고, 화면 이동은 GuestOnly 가 한다
function CredentialsForm({ mode, email }: { mode: AuthMode; email?: string }) {
  const queryClient = useQueryClient();
  const { submit, button, password } = FORMS[mode];
  const [state, formAction, pending] = useActionState(
    async (_prev: AuthFormState, formData: FormData) => {
      const result = await submit(formData);
      if (result.me) setMe(queryClient, result.me);
      return result;
    },
    {},
  );

  return (
    <form action={formAction} className="flex flex-col gap-4">
      {/* 확인한 이메일은 고칠 수 없지만, 비밀번호 관리자가 계정과 함께 저장하도록 보여 준다 */}
      <EmailField defaultValue={email ?? state.values?.email} readOnly={email !== undefined} />
      {email !== undefined && (
        <Field
          label="인증 코드"
          name="code"
          inputMode="numeric"
          autoComplete="one-time-code"
          pattern="[0-9]{8}"
          maxLength={8}
          title="숫자 8자리"
          autoFocus
          defaultValue={state.values?.code}
        />
      )}
      {mode === "signup" && (
        <Field
          label="닉네임"
          name="nickname"
          autoComplete="nickname"
          maxLength={20}
          defaultValue={state.values?.nickname}
        />
      )}
      <Field
        label={password}
        name="password"
        type="password"
        autoComplete={mode === "login" ? "current-password" : "new-password"}
        minLength={mode === "login" ? undefined : 8}
      />
      <FormError message={state.error} />
      <Button type="submit" disabled={pending}>
        {pending ? "잠시만요..." : button}
      </Button>
    </form>
  );
}

function EmailField(props: Pick<ComponentProps<"input">, "defaultValue" | "readOnly">) {
  return (
    <Field
      label="이메일"
      name="email"
      type="email"
      autoComplete="email"
      maxLength={254}
      {...props}
    />
  );
}

function Field({ label, ...props }: { label: string } & ComponentProps<"input">) {
  const id = useId();
  return (
    <div className="flex flex-col gap-2">
      <Label htmlFor={id}>{label}</Label>
      <Input id={id} required {...props} />
    </div>
  );
}

function FormError({ message }: { message?: string }) {
  return (
    message && (
      <p role="alert" className="text-sm text-destructive">
        {message}
      </p>
    )
  );
}
