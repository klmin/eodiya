import { expect, test } from "@playwright/test";

import { requestCode, signUp } from "./sign-up";

test("비밀번호를 바꾸면 다른 기기는 로그아웃되고 새 비밀번호로 로그인된다", async ({
  page,
  browser,
}) => {
  await page.goto("/");
  const email = await signUp(page, "민");
  await expect(page.getByText("아직 방이 없어요")).toBeVisible();

  const otherContext = await browser.newContext();
  const other = await otherContext.newPage();
  await other.goto("/login");
  await other.getByRole("link", { name: "비밀번호를 잊었나요?" }).click();
  await requestCode(other, email, "비밀번호 재설정 코드");
  await other.getByLabel("새 비밀번호").fill("new-correct-horse");
  await other.getByRole("button", { name: "비밀번호 바꾸기" }).click();
  await expect(other.getByText("아직 방이 없어요")).toBeVisible();

  await page.reload();
  await expect(page.getByRole("button", { name: "로그인" })).toBeVisible();
  await page.getByLabel("이메일").fill(email);
  await page.getByLabel("비밀번호").fill("new-correct-horse");
  await page.getByRole("button", { name: "로그인" }).click();
  await expect(page.getByText("아직 방이 없어요")).toBeVisible();
  await otherContext.close();
});
