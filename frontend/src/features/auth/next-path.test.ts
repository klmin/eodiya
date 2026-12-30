import { describe, expect, it } from "vitest";

import { safeNextPath, withNext } from "./next-path";

describe("safeNextPath", () => {
  it("같은 출처의 경로는 그대로 돌려준다", () => {
    expect(safeNextPath("/join/abc?x=1")).toBe("/join/abc?x=1");
  });

  it.each([
    null,
    "",
    "https://evil.example",
    "//evil.example",
    "/\\evil.example",
    "javascript:1",
    "//[",
  ])("%s 는 처음 화면으로 바꾼다", (value) => {
    expect(safeNextPath(value)).toBe("/");
  });
});

it("withNext 는 돌아갈 주소를 인코딩한다", () => {
  expect(withNext("/login", "/join/a?b=c")).toBe("/login?next=%2Fjoin%2Fa%3Fb%3Dc");
  expect(withNext("/login", "/")).toBe("/login");
});
