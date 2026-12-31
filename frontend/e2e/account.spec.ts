import { expect, test } from "@playwright/test";

import { signUp } from "./sign-up";

test("닉네임을 바꾸고, 탈퇴하면 다시 로그인할 수 없다", async ({ page }) => {
  await page.goto("/");
  const email = await signUp(page, "민");
  await page.getByRole("link", { name: "민", exact: true }).click();
  await page.getByLabel("닉네임").fill("새 이름");
  await page.getByRole("button", { name: "닉네임 바꾸기" }).click();
  await expect(page.getByText("닉네임을 바꿨어요.")).toBeVisible();
  await page.getByRole("link", { name: "내 방으로" }).click();
  await page.getByRole("link", { name: "새 이름" }).click();

  page.on("dialog", (dialog) => dialog.accept());
  await page.getByLabel("비밀번호", { exact: true }).fill("wrong-password");
  await page.getByRole("button", { name: "탈퇴하기" }).click();
  await expect(page.getByText("비밀번호가 맞지 않습니다.")).toBeVisible();
  await page.getByLabel("비밀번호", { exact: true }).fill("correct-horse");
  await page.getByRole("button", { name: "탈퇴하기" }).click();

  await expect(page.getByRole("button", { name: "로그인" })).toBeVisible();
  await page.getByLabel("이메일").fill(email);
  await page.getByLabel("비밀번호").fill("correct-horse");
  await page.getByRole("button", { name: "로그인" }).click();
  await expect(page.getByText("이메일이나 비밀번호가 맞지 않습니다.")).toBeVisible();
});
