// 닉네임에는 빈칸이 들어갈 수 있다. 메일 주소가 아니게 @ 는 맨 앞이나 빈칸 뒤에 있어야 한다
const TYPING = /(^|\s)@([^@\n]*)$/;

/** 글 끝에서 부르고 있는 이름의 후보. 부르는 중이 아니면 비어 있다. */
export function mentionCandidates(text: string, nicknames: string[]): string[] {
  const typed = TYPING.exec(text)?.[2];
  if (typed === undefined) return [];
  return [...new Set(nicknames)].filter((nickname) => nickname.startsWith(typed));
}

/** 쓰던 이름을 고른 닉네임으로 채운다. */
export function completeMention(text: string, nickname: string): string {
  return text.replace(TYPING, (_, before: string) => `${before}@${nickname} `);
}
