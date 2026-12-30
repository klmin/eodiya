import { useMutation, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { logout, meKey } from "@/lib/api/members";

export function LogoutButton() {
  const queryClient = useQueryClient();
  const { mutate, isPending } = useMutation({
    mutationFn: logout,
    onSuccess: () => {
      // 다음 사람에게 앞 사람의 방이 보이지 않게 캐시를 비운다
      queryClient.removeQueries({ predicate: (q) => q.queryKey[0] !== meKey[0] });
      queryClient.setQueryData(meKey, null);
    },
  });
  return (
    <Button variant="ghost" size="sm" disabled={isPending} onClick={() => mutate()}>
      로그아웃
    </Button>
  );
}
