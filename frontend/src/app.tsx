import { Route, Routes } from "react-router";

import { GuestOnly, MembersOnly } from "@/features/auth/guards";
import { AccountPage } from "@/pages/account-page";
import { HomePage } from "@/pages/home-page";
import { JoinPage } from "@/pages/join-page";
import { LoginPage } from "@/pages/login-page";
import { NotFoundPage } from "@/pages/not-found-page";
import { OperatorPage } from "@/pages/operator-page";
import { RoomPage } from "@/pages/room-page";
import { TermsPage } from "@/pages/terms-page";

// 화면 경로. nginx 는 /api 와 정적 파일이 아닌 모든 경로에 index.html 을 돌려주고, 여기서 화면을 고른다
export function App() {
  return (
    <Routes>
      <Route element={<GuestOnly />}>
        <Route path="login" element={<LoginPage />} />
      </Route>
      <Route element={<MembersOnly />}>
        <Route index element={<HomePage />} />
        <Route path="account" element={<AccountPage />} />
        {/* 읽는 동안에도 켜 둔 위치 공유가 이어지게 로그인한 화면 안에 하나 더 둔다 */}
        <Route
          path="account/terms/:name"
          element={<TermsPage back={{ to: "/account", label: "내 계정으로" }} />}
        />
        <Route path="operator" element={<OperatorPage />} />
        <Route path="rooms/:id" element={<RoomPage />} />
        <Route path="join/:code" element={<JoinPage />} />
      </Route>
      <Route path="terms/:name" element={<TermsPage back={{ to: "/", label: "어디야?" }} />} />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
