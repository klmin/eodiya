import type { Page } from "@playwright/test";

/** 처음 온 사람으로 로그인한다. 다시 로그인할 때 쓸 계정 이름을 준다. */
export async function signUp(page: Page, nickname: string): Promise<string> {
  const account = crypto.randomUUID();
  await login(page, account, nickname);
  return account;
}

/** 가짜 로그인 서버(compose.yaml 의 sso)의 화면에서 로그인한다. */
export async function login(page: Page, account: string, nickname: string) {
  await page.getByRole("button", { name: "로그인하고 시작하기" }).click();
  await page.locator("[name=username]").fill(account);
  await page.locator("[name=claims]").fill(JSON.stringify({ nickname }));
  await page.getByRole("button", { name: "Sign-in" }).click();
}
