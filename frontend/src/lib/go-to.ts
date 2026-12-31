/** 다른 사이트(로그인 서버)로 옮겨 간다. 이 화면은 사라진다. */
export function goTo(url: string) {
  window.location.assign(url);
}
