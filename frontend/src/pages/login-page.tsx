import { useSearchParams } from "react-router";

import { Card, CardContent } from "@/components/ui/card";
import { LoginButton } from "@/features/auth/login-button";
import { recallNext, safeNextPath } from "@/features/auth/next-path";
import { TermsLinks } from "@/features/terms/terms-links";

// 가입, 비밀번호 찾기, 소셜 로그인은 모두 로그인 서버의 화면에 있다 (ADR 0022)
export function LoginPage() {
  const [searchParams] = useSearchParams();
  const failed = searchParams.has("error");
  const next = failed ? recallNext() : safeNextPath(searchParams.get("next"));
  return (
    <main className="mx-auto flex w-full max-w-sm flex-1 flex-col justify-center gap-6 px-4 py-12">
      <header className="text-center">
        <h1 className="text-3xl font-semibold">📍 어디야?</h1>
        <p className="mt-2 text-sm text-muted-foreground">서로 켠 사람끼리만 보는 위치 공유</p>
      </header>
      <Card>
        <CardContent>
          <LoginButton next={next} failed={failed} />
        </CardContent>
      </Card>
      <p className="text-center text-sm text-muted-foreground">
        처음이어도 여기서 가입할 수 있어요.{" "}
        <a className="underline" href="/about">
          어떤 서비스인가요?
        </a>
      </p>
      <TermsLinks />
    </main>
  );
}
