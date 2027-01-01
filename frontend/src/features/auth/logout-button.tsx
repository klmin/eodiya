import { useMutation, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { logout } from "@/lib/api/members";

import { leaveTo } from "./leave";
import { setMe } from "./me-cache";

export function LogoutButton() {
  const queryClient = useQueryClient();
  const { mutate, isPending } = useMutation({
    mutationFn: logout,
    onSuccess: async ({ url }) => {
      setMe(queryClient, null);
      await leaveTo(url);
    },
  });
  return (
    <Button variant="ghost" size="sm" disabled={isPending} onClick={() => mutate()}>
      로그아웃
    </Button>
  );
}
