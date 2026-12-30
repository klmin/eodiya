import { useMutation, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { forgetPush } from "@/features/push/browser-push";
import { logout } from "@/lib/api/members";

import { setMe } from "./me-cache";

export function LogoutButton() {
  const queryClient = useQueryClient();
  const { mutate, isPending } = useMutation({
    mutationFn: logout,
    onSuccess: () => {
      setMe(queryClient, null);
      // 다음에 로그인하는 사람에게 이어지지 않게 한다
      forgetPush().catch(() => {});
    },
  });
  return (
    <Button variant="ghost" size="sm" disabled={isPending} onClick={() => mutate()}>
      로그아웃
    </Button>
  );
}
