import { readFileSync } from "node:fs";

import { expect, it } from "vitest";

import { findTerms, TERMS_VERSION } from "./documents";

// 다르면 아무도 동의할 수 없어 모두 못 쓰게 된다
it("백엔드와 판이 같다", () => {
  const backend = readFileSync(
    "../backend/member/src/main/kotlin/com/klmin/eodiya/member/domain/Terms.kt",
    "utf8",
  );
  expect(backend).toContain(`const val VERSION = "${TERMS_VERSION}"`);
});

it("없는 이름은 찾지 않는다", () => {
  expect(findTerms("privacy")?.title).toBe("개인정보 처리방침");
  expect([undefined, "", "toString"].map(findTerms)).toEqual([undefined, undefined, undefined]);
});
