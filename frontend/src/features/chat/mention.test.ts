import { expect, it } from "vitest";

import { completeMention, mentionCandidates, splitMentions } from "./mention";

const NAMES = ["민", "민수", "강남 사는 지우", "민"];

it("글 끝에서 부르는 중일 때만 후보를 낸다", () => {
  expect(mentionCandidates("@", NAMES)).toEqual(["민", "민수", "강남 사는 지우"]);
  expect(mentionCandidates("어디야 @민", NAMES)).toEqual(["민", "민수"]);
  expect(mentionCandidates("@강남 사", NAMES)).toEqual(["강남 사는 지우"]);
  for (const text of ["", "민", "me@민", "@민 어디야", "@민수 ", "@없는"])
    expect(mentionCandidates(text, NAMES)).toEqual([]);
});

it("쓰던 이름만 채운다", () => {
  expect(completeMention("@민 이랑\n@강", "강남 사는 지우")).toBe("@민 이랑\n@강남 사는 지우 ");
  expect(completeMention("@", "$&")).toBe("@$& ");
});

// 서버의 ChatMessageTest.findsWhoIsCalledByNickname 과 같은 경우다
it.each([
  ["@민 어디야?", ["민"]],
  ["@민수야 @강남 사는 지우\n@민", ["민수", "강남 사는 지우", "민"]],
  ["민수 어디야", []],
  ["me@민", []],
  ["@ 민", []],
  ["@모르는사람", []],
  ["@", []],
  ["", []],
])("%s 에서 부른 이름을 찾는다", (text, expected) => {
  const parts = splitMentions(text, NAMES);
  expect(parts.flatMap((part) => part.nickname ?? [])).toEqual(expected);
  expect(parts.map((part) => part.value).join("")).toBe(text);
});
