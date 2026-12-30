import { Link, useSearchParams } from "react-router";

import { Card, CardContent } from "@/components/ui/card";
import { AuthForm, type AuthMode } from "@/features/auth/auth-form";
import { safeNextPath, withNext } from "@/features/auth/next-path";

export function AuthPage({ mode }: { mode: AuthMode }) {
  const [searchParams] = useSearchParams();
  const next = safeNextPath(searchParams.get("next"));
  const isLogin = mode === "login";
  return (
    <main className="mx-auto flex w-full max-w-sm flex-1 flex-col justify-center gap-6 px-4 py-12">
      <header className="text-center">
        <h1 className="text-3xl font-semibold">📍 어디야?</h1>
        <p className="mt-2 text-sm text-muted-foreground">서로 켠 사람끼리만 보는 위치 공유</p>
      </header>
      <Card>
        <CardContent>
          <AuthForm key={mode} mode={mode} />
        </CardContent>
      </Card>
      {isLogin && (
        <Link
          className="text-center text-sm text-muted-foreground underline"
          to={withNext("/reset-password", next)}
        >
          비밀번호를 잊었나요?
        </Link>
      )}
      <p className="text-center text-sm text-muted-foreground">
        {isLogin ? "처음이신가요? " : mode === "signup" ? "이미 가입했나요? " : "기억나셨나요? "}
        <Link
          className="text-foreground underline"
          to={withNext(isLogin ? "/signup" : "/login", next)}
        >
          {isLogin ? "가입하기" : "로그인"}
        </Link>
      </p>
    </main>
  );
}
