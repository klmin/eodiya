import { Link } from "react-router";

import { LogoutButton } from "@/features/auth/logout-button";
import { useMe } from "@/features/auth/use-me";
import { PushToggle } from "@/features/push/push-toggle";
import { OpenRoomForm } from "@/features/rooms/open-room-form";
import { RoomList } from "@/features/rooms/room-list";

export function HomePage() {
  const me = useMe();
  return (
    <main className="mx-auto flex w-full max-w-xl flex-col gap-8 px-4 py-8">
      <header className="flex items-center justify-between">
        <h1 className="text-2xl font-semibold">📍 어디야?</h1>
        <div className="flex items-center gap-1 text-sm">
          <Link className="underline" to="/account">
            {me.nickname}
          </Link>
          <LogoutButton />
        </div>
      </header>
      <PushToggle memberId={me.id} />
      <OpenRoomForm />
      <section className="flex flex-col gap-3">
        <h2 className="font-semibold">내 방</h2>
        <RoomList />
      </section>
    </main>
  );
}
