import { Route, Routes } from "react-router";

import { GuestOnly, MembersOnly } from "@/features/auth/guards";
import { AccountPage } from "@/pages/account-page";
import { AuthPage } from "@/pages/auth-page";
import { HomePage } from "@/pages/home-page";
import { JoinPage } from "@/pages/join-page";
import { NotFoundPage } from "@/pages/not-found-page";
import { RoomPage } from "@/pages/room-page";

// 화면 경로. nginx 는 /api 와 정적 파일이 아닌 모든 경로에 index.html 을 돌려주고, 여기서 화면을 고른다
export function App() {
  return (
    <Routes>
      <Route element={<GuestOnly />}>
        <Route path="login" element={<AuthPage mode="login" />} />
        <Route path="signup" element={<AuthPage mode="signup" />} />
        <Route path="reset-password" element={<AuthPage mode="reset" />} />
      </Route>
      <Route element={<MembersOnly />}>
        <Route index element={<HomePage />} />
        <Route path="account" element={<AccountPage />} />
        <Route path="rooms/:id" element={<RoomPage />} />
        <Route path="join/:code" element={<JoinPage />} />
      </Route>
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
