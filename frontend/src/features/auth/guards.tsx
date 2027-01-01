import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Fragment } from "react";
import { Navigate, Outlet, useLocation, useSearchParams } from "react-router";

import { Loading, LoadError } from "@/components/query-state";
import { SharingReporter } from "@/features/location/sharing-reporter";
import { PushKeeper } from "@/features/push/push-keeper";
import { TermsAgreement } from "@/features/terms/terms-agreement";
import { getMe, meKey } from "@/lib/api/members";

import { Suspended } from "./suspended";
import { forgetOtherMember } from "./me-cache";
import { recallNext, safeNextPath, withNext } from "./next-path";

function useMeQuery() {
  const queryClient = useQueryClient();
  return useQuery({
    queryKey: meKey,
    queryFn: async ({ signal }) => {
      const me = await getMe(signal);
      forgetOtherMember(queryClient, me);
      return me;
    },
    staleTime: 60_000,
  });
}

// 화면을 숨기는 것은 편의일 뿐이고 권한은 항상 백엔드가 확인한다
export function MembersOnly() {
  const { data: me, isPending, error, refetch } = useMeQuery();
  const location = useLocation();
  if (isPending) return <Loading />;
  // 잠깐 끊긴 것뿐이면 화면을 바꾸지 않는다. SharingReporter 가 사라지면 위치 공유도 멈춘다
  if (error && me === undefined) return <LoadError error={error} onRetry={() => void refetch()} />;
  if (!me) return <Navigate to={withNext("/login", location.pathname + location.search)} replace />;
  if (me.suspended) return <Suspended />;
  if (!me.agreedToTerms) return <TermsAgreement key={me.id} />;
  return (
    <Fragment key={me.id}>
      <SharingReporter />
      <PushKeeper memberId={me.id} />
      <Outlet context={me} />
    </Fragment>
  );
}

export function GuestOnly() {
  const { data: me, isPending } = useMeQuery();
  const [searchParams] = useSearchParams();
  if (isPending) return <Loading />;
  if (!me) return <Outlet />;
  // 로그인 서버에서 돌아왔으면 주소에 next 가 없다
  const next = searchParams.get("next");
  return <Navigate to={next ? safeNextPath(next) : recallNext()} replace />;
}
