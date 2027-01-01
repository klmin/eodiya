import { WithdrawForm } from "@/features/account/withdraw-form";

import { LogoutButton } from "./logout-button";

/** 운영자가 이용을 막은 사람에게 다른 화면 대신 나온다. */
export function Suspended() {
  return (
    <main className="mx-auto flex w-full max-w-sm flex-1 flex-col justify-center gap-6 px-4 py-12">
      <header>
        <h1 className="text-2xl font-semibold">이용이 제한되었어요</h1>
        <p className="mt-2 text-sm text-muted-foreground">
          신고를 확인한 운영자가 이 계정의 이용을 막았어요. 이유가 궁금하거나 잘못되었다고 생각하면{" "}
          <a className="underline" href="mailto:help@klmin.dev">
            help@klmin.dev
          </a>
          로 알려 주세요. 탈퇴하고 다시 가입해도 제한은 풀리지 않아요.
        </p>
      </header>
      <WithdrawForm />
      <div className="flex justify-center">
        <LogoutButton />
      </div>
    </main>
  );
}
