import { QueryClient } from "@tanstack/react-query";
import { expect, it } from "vitest";

import { setMe } from "./me-cache";

const A = { id: "a", nickname: "A", agreedToTerms: true, suspended: false, operator: false };
const B = { id: "b", nickname: "B", agreedToTerms: true, suspended: false, operator: false };

it.each([
  ["로그아웃하면", null],
  ["다른 회원이 되면", B],
])("%s 앞 사람의 방 캐시를 지운다", (_name, next) => {
  const queryClient = new QueryClient();
  setMe(queryClient, A);
  queryClient.setQueryData(["rooms", "detail", "1"], { inviteCode: "secret" });

  setMe(queryClient, next);

  expect(queryClient.getQueryData(["rooms", "detail", "1"])).toBeUndefined();
});

it("같은 회원이면 캐시를 그대로 둔다", () => {
  const queryClient = new QueryClient();
  setMe(queryClient, A);
  queryClient.setQueryData(["rooms", "list"], []);

  setMe(queryClient, { ...A });

  expect(queryClient.getQueryData(["rooms", "list"])).toEqual([]);
});
