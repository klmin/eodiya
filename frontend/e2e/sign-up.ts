import { expect, type Page } from "@playwright/test";

const MAILPIT_URL = process.env.MAILPIT_URL ?? "http://localhost:8025";

export async function signUp(page: Page, nickname: string): Promise<string> {
  const email = `${crypto.randomUUID()}@example.com`;
  await page.getByRole("link", { name: "가입하기" }).click();
  await requestCode(page, email);
  await page.getByLabel("닉네임").fill(nickname);
  await page.getByLabel("비밀번호").fill("correct-horse");
  await page.getByRole("button", { name: "가입하고 시작하기" }).click();
  return email;
}

/** 코드를 받아 채운다. 메일은 이메일마다 하나만 온다고 본다. */
export async function requestCode(page: Page, email: string, subject = "가입 인증 코드") {
  const button = page.getByRole("button", { name: "인증 코드 받기" });
  // 이메일 칸은 로그인 화면에도 있어서, 화면이 바뀐 뒤에 입력한다
  await expect(button).toBeVisible();
  await page.getByLabel("이메일").fill(email);
  await button.click();
  await page.getByLabel("인증 코드").fill(await readCode(email, subject));
}

async function readCode(email: string, subject: string): Promise<string> {
  let code: string | undefined;
  await expect(async () => {
    const query = new URLSearchParams({ query: `to:"${email}" subject:"${subject}"` });
    const response = await fetch(`${MAILPIT_URL}/api/v1/search?${query}`);
    const { messages } = (await response.json()) as { messages: { Snippet: string }[] };
    code = messages[0]?.Snippet.match(/[0-9]{6}/)?.[0];
    expect(code).toBeDefined();
  }).toPass({ timeout: 10_000 });
  return code!;
}
