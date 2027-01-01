import { useQueryClient } from "@tanstack/react-query";
import { useActionState, useState } from "react";

import { FormError } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { WithdrawForm } from "@/features/account/withdraw-form";
import { LogoutButton } from "@/features/auth/logout-button";
import type { ActionState } from "@/lib/action-state";
import { meKey } from "@/lib/api/members";

import { submitAgreement } from "./actions";
import { TERMS, TERMS_NAMES } from "./documents";

const ADULT_ENOUGH = "age";
const ITEMS = [ADULT_ENOUGH, ...TERMS_NAMES] as const;
type Item = (typeof ITEMS)[number];

/** 처음 왔거나 약관이 바뀌었을 때, 다른 화면 대신 나온다. 모두 꼭 필요한 것이라 하나라도 빠지면 시작할 수 없다. */
export function TermsAgreement() {
  const queryClient = useQueryClient();
  const [checked, setChecked] = useState<Item[]>([]);
  const [state, formAction, pending] = useActionState(async (): Promise<ActionState> => {
    const result = await submitAgreement();
    if (result.done) await queryClient.invalidateQueries({ queryKey: meKey });
    return result;
  }, {});
  const all = checked.length === ITEMS.length;
  const toggle = (item: Item) =>
    setChecked((now) => (now.includes(item) ? now.filter((it) => it !== item) : [...now, item]));

  return (
    <main className="mx-auto flex w-full max-w-sm flex-1 flex-col justify-center gap-6 px-4 py-12">
      <header>
        <h1 className="text-2xl font-semibold">시작하기 전에</h1>
        <p className="mt-2 text-sm text-muted-foreground">
          위치는 방에서 직접 켠 동안에만 나누고, 지나온 길은 저장하지 않아요.
        </p>
      </header>
      <form action={formAction} className="flex flex-col gap-4 text-sm">
        <label className="flex items-center gap-2 border-b pb-4 font-medium">
          <input
            type="checkbox"
            className="accent-primary"
            checked={all}
            onChange={() => setChecked(all ? [] : [...ITEMS])}
          />
          모두 동의해요
        </label>
        {ITEMS.map((item) => (
          <div key={item} className="flex items-center justify-between gap-4">
            <label className="flex items-center gap-2">
              <input
                type="checkbox"
                className="accent-primary"
                checked={checked.includes(item)}
                onChange={() => toggle(item)}
              />
              {item === ADULT_ENOUGH ? "만 14세 이상이에요" : `${TERMS[item].title}에 동의해요`}
            </label>
            {item !== ADULT_ENOUGH && (
              // 고른 것이 사라지지 않게 새 창에서 연다
              <a
                className="shrink-0 text-muted-foreground underline"
                href={`/terms/${item}`}
                target="_blank"
                rel="noreferrer"
                aria-label={`${TERMS[item].title} 보기`}
              >
                보기
              </a>
            )}
          </div>
        ))}
        <FormError message={state.error} />
        <Button type="submit" disabled={pending || !all}>
          시작하기
        </Button>
      </form>
      <div className="flex justify-center">
        <LogoutButton />
      </div>
      <details className="text-sm">
        <summary className="cursor-pointer text-center text-muted-foreground">
          동의하지 않고 탈퇴하기
        </summary>
        <div className="mt-4">
          <WithdrawForm />
        </div>
      </details>
    </main>
  );
}
