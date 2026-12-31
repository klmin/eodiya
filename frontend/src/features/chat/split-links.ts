// 주소에 쓰는 글자(ASCII)까지만 잡는다. "https://a.kr에서" 처럼 붙여 쓴 조사는 주소가 아니다
const LINK = /https?:\/\/[A-Za-z0-9][!-~]*/g;
const TRAILING = /[.,!?:;'"<>]+$/;

export function splitLinks(text: string): { value: string; link: boolean }[] {
  const parts: { value: string; link: boolean }[] = [];
  let end = 0;
  for (const match of text.matchAll(LINK)) {
    const url = trimEnd(match[0]);
    parts.push({ value: text.slice(end, match.index), link: false }, { value: url, link: true });
    end = match.index + url.length;
  }
  parts.push({ value: text.slice(end), link: false });
  return parts.filter((part) => part.value);
}

// 문장 부호와, 주소 안에서 열지 않은 닫는 괄호는 문장의 것이다
function trimEnd(url: string): string {
  const trimmed = url.replace(TRAILING, "");
  const unopened = trimmed.split(")").length > trimmed.split("(").length;
  return trimmed.endsWith(")") && unopened ? trimEnd(trimmed.slice(0, -1)) : trimmed;
}
