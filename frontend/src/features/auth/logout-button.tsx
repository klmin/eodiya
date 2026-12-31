import { useMutation, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { forgetPush } from "@/features/push/browser-push";
import { logout } from "@/lib/api/members";
import { goTo } from "@/lib/go-to";

import { setMe } from "./me-cache";

const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

export function LogoutButton() {
  const queryClient = useQueryClient();
  const { mutate, isPending } = useMutation({
    mutationFn: logout,
    onSuccess: async ({ url }) => {
      setMe(queryClient, null);
      // 다음에 로그인하는 사람에게 이어지지 않게 한다. 화면이 사라지기 전에 끝내되, 오래 붙잡지는 않는다
      await Promise.race([forgetPush().catch(() => {}), wait(2_000)]);
      goTo(url);
    },
  });
  return (
    <Button variant="ghost" size="sm" disabled={isPending} onClick={() => mutate()}>
      로그아웃
    </Button>
  );
}
