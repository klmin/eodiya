import { readFile } from "node:fs/promises";

import { expect, test } from "@playwright/test";

import { login, signUp } from "./sign-up";

test("닉네임을 바꾸고, 탈퇴하면 같은 계정으로 와도 새 회원이다", async ({ page }) => {
  await page.goto("/");
  const account = await signUp(page, "민");
  await page.getByRole("link", { name: "민", exact: true }).click();
  await page.getByLabel("닉네임").fill("새 이름");
  await page.getByRole("button", { name: "닉네임 바꾸기" }).click();
  await expect(page.getByText("닉네임을 바꿨어요.")).toBeVisible();

  // 바꾼 이름은 다시 로그인해도 남는다
  await page.getByRole("link", { name: "내 방으로" }).click();
  await page.getByRole("button", { name: "로그아웃" }).click();
  await login(page, account, "민");
  await page.getByRole("link", { name: "새 이름" }).click();

  const downloading = page.waitForEvent("download");
  await page.getByRole("button", { name: "내 정보 내려받기" }).click();
  const file = await readFile(await (await downloading).path(), "utf8");
  expect(JSON.parse(file)["계정"]["닉네임"]).toBe("새 이름");

  page.on("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "탈퇴하기" }).click();
  await signUp(page, "돌아온 민", account);
  await expect(page.getByRole("link", { name: "돌아온 민" })).toBeVisible();
});

test("다른 기기를 로그아웃시키면 그 기기는 다시 로그인해야 한다", async ({ page, browser }) => {
  await page.goto("/");
  const account = await signUp(page, "민");
  await expect(page.getByText("아직 방이 없어요")).toBeVisible();
  const otherContext = await browser.newContext();
  const other = await otherContext.newPage();
  await other.goto("/");
  await login(other, account, "민");
  await expect(other.getByText("아직 방이 없어요")).toBeVisible();

  await page.getByRole("link", { name: "민", exact: true }).click();
  await page.getByRole("button", { name: "다른 기기 모두 로그아웃" }).click();
  await expect(page.getByText("다른 기기를 모두 로그아웃했어요.")).toBeVisible();

  await other.reload();
  await expect(other.getByRole("button", { name: "로그인하고 시작하기" })).toBeVisible();
  await page.reload();
  await expect(page.getByRole("heading", { name: "내 계정" })).toBeVisible();
  await otherContext.close();
});
