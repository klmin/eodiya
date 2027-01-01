import { Link } from "react-router";

import { useMe } from "@/features/auth/use-me";
import { ReportList } from "@/features/operator/report-list";
import { SuspendedList } from "@/features/operator/suspended-list";
import { UsageStats } from "@/features/operator/usage-stats";

import { NotFoundPage } from "./not-found-page";

export function OperatorPage() {
  const me = useMe();
  if (!me.operator) return <NotFoundPage />;
  return (
    <main className="mx-auto flex w-full max-w-xl flex-col gap-8 px-4 py-8">
      <header className="flex flex-col gap-1">
        <Link className="text-sm text-muted-foreground underline" to="/account">
          내 계정으로
        </Link>
        <h1 className="text-2xl font-semibold">운영</h1>
      </header>
      <section className="flex flex-col gap-3">
        <h2 className="font-semibold">신고</h2>
        <ReportList />
      </section>
      <section className="flex flex-col gap-3 border-t pt-8">
        <h2 className="font-semibold">이용이 막힌 사람</h2>
        <SuspendedList />
      </section>
      <section className="flex flex-col gap-3 border-t pt-8">
        <h2 className="font-semibold">최근 2주</h2>
        <UsageStats />
      </section>
    </main>
  );
}
