import { expect, it } from "vitest";

import { readLabel } from "./read-label";

const read = (after: number, upTo: number) => ({ after, upTo });

it.each([
  ["아무도 읽지 않았다", [read(0, 4), read(0, 0)], null],
  ["둘 중 하나가 읽었다", [read(0, 5), read(0, 4)], "1명 읽음"],
  ["모두 읽었다", [read(0, 5), read(3, 9)], "모두 읽음"],
  ["둘만 있는 방", [read(0, 5)], "읽음"],
  ["나중에 들어온 사람은 세지 않는다", [read(0, 5), read(5, 9)], "읽음"],
  ["혼자 있는 방", [], null],
])("%s", (_, reads, expected) => {
  expect(readLabel(5, reads)).toBe(expected);
});
