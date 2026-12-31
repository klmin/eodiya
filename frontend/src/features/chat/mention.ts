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

/** 방에 있는 사람들의 닉네임. all 에는 나도 있다. */
export type Nicknames = { all: string[]; mine: string };

type Part = { value: string; nickname?: string };

/** 글을 부른 부분과 나머지로 나눈다. 서버가 부른 사람을 찾는 규칙(ChatMessage.mentioned)과 같다. */
export function splitMentions(text: string, nicknames: string[]): Part[] {
  const longestFirst = nicknames.toSorted((a, b) => b.length - a.length);
  const parts: Part[] = [];
  let end = 0;
  for (const { index } of text.matchAll(/(?:^|\s)@/g)) {
    const at = text.indexOf("@", index);
    const nickname = longestFirst.find((name) => text.startsWith(name, at + 1));
    if (nickname === undefined || at < end) continue;
    parts.push({ value: text.slice(end, at) }, { value: `@${nickname}`, nickname });
    end = at + 1 + nickname.length;
  }
  parts.push({ value: text.slice(end) });
  return parts.filter((part) => part.value);
}
