import { Link } from "react-router";

import { LogoutOthers } from "@/features/account/logout-others";
import { NicknameForm } from "@/features/account/nickname-form";
import { PasswordForm } from "@/features/account/password-form";
import { WithdrawForm } from "@/features/account/withdraw-form";
import { useMe } from "@/features/auth/use-me";
import { BlockedList } from "@/features/blocks/blocked-list";

export function AccountPage() {
  const me = useMe();
  return (
    <main className="mx-auto flex w-full max-w-sm flex-col gap-8 px-4 py-8">
      <header className="flex flex-col gap-1">
        <Link className="text-sm text-muted-foreground underline" to="/">
          내 방으로
        </Link>
        <h1 className="text-2xl font-semibold">내 계정</h1>
        <p className="text-sm text-muted-foreground">{me.email}</p>
      </header>
      <NicknameForm />
      <section className="flex flex-col gap-3 border-t pt-8">
        <h2 className="font-semibold">비밀번호</h2>
        <PasswordForm />
      </section>
      <section className="flex flex-col gap-3 border-t pt-8">
        <h2 className="font-semibold">다른 기기</h2>
        <LogoutOthers />
      </section>
      <section className="flex flex-col gap-3 border-t pt-8">
        <h2 className="font-semibold">차단한 사람</h2>
        <BlockedList />
      </section>
      <section className="flex flex-col gap-3 border-t pt-8">
        <h2 className="font-semibold">회원 탈퇴</h2>
        <WithdrawForm />
      </section>
    </main>
  );
}
