import { expect, it } from "vitest";

import { completeMention, mentionCandidates } from "./mention";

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
