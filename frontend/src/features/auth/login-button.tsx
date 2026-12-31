import { useMutation } from "@tanstack/react-query";

import { FormError } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { startLogin } from "@/lib/api/members";
import { goTo } from "@/lib/go-to";

import { rememberNext } from "./next-path";

export function LoginButton({ next, failed }: { next: string; failed: boolean }) {
  const { mutate, isPending, error } = useMutation({
    mutationFn: startLogin,
    onSuccess: ({ url }) => {
      rememberNext(next);
      goTo(url);
    },
  });
  const message = failed ? "로그인하지 못했어요. 다시 시도해 주세요." : undefined;
  return (
    <div className="flex flex-col gap-4">
      <FormError message={error ? errorMessage(error) : message} />
      <Button size="lg" disabled={isPending} onClick={() => mutate()}>
        {isPending ? "잠시만요..." : "로그인하고 시작하기"}
      </Button>
    </div>
  );
}
