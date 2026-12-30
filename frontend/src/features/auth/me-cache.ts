import type { QueryClient } from "@tanstack/react-query";

import { type Me, meKey } from "@/lib/api/members";

// 로그인한 회원이 바뀌면(다른 탭에서 바뀐 것도 포함) 앞 사람이 조회한 방과 초대 링크를 캐시에서 지운다
export function forgetOtherMember(queryClient: QueryClient, me: Me | null) {
  const previous = queryClient.getQueryData<Me | null>(meKey);
  if (previous?.id !== me?.id) {
    queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== meKey[0] });
  }
}

export function setMe(queryClient: QueryClient, me: Me | null) {
  forgetOtherMember(queryClient, me);
  queryClient.setQueryData(meKey, me);
}
