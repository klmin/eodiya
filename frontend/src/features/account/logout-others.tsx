import { useMutation } from "@tanstack/react-query";

import { FormError } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { logoutOthers } from "@/lib/api/members";

export function LogoutOthers() {
  const { mutate, isPending, isSuccess, error } = useMutation({ mutationFn: logoutOthers });
  return (
    <div className="flex flex-col gap-4">
      <p className="text-sm text-muted-foreground">
        휴대폰을 잃어버렸거나 다른 컴퓨터에 로그인해 두었다면 여기서 로그아웃하세요. 지금 이 기기는
        그대로예요.
      </p>
      <FormError message={error ? errorMessage(error) : undefined} />
      {isSuccess && (
        <p role="status" className="text-sm text-muted-foreground">
          다른 기기를 모두 로그아웃했어요.
        </p>
      )}
      <Button variant="outline" disabled={isPending} onClick={() => mutate()}>
        {isPending ? "잠시만요..." : "다른 기기 모두 로그아웃"}
      </Button>
    </div>
  );
}
