// 로그인 뒤 돌아갈 주소. 다른 사이트로 보내는 데 쓰이지 않게 같은 출처의 경로만 받는다
export function safeNextPath(value: string | null): string {
  if (!value?.startsWith("/")) return "/";
  // 주소로 읽을 수 없는 값("//[" 등)이면 null
  const url = URL.parse(value, window.location.origin);
  return url?.origin === window.location.origin ? url.pathname + url.search : "/";
}

export function withNext(path: string, next: string): string {
  return next === "/" ? path : `${path}?${new URLSearchParams({ next })}`;
}

// 로그인 서버에 다녀오는 동안 이 탭에 적어 둔다. 로그인할 때마다 새로 적는다
const NEXT_KEY = "login.next";

export function rememberNext(next: string) {
  sessionStorage.setItem(NEXT_KEY, next);
}

export function recallNext(): string {
  return safeNextPath(sessionStorage.getItem(NEXT_KEY));
}
