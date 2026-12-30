import { expect, type Page, test } from "@playwright/test";

async function signUp(page: Page, nickname: string) {
  await page.getByRole("link", { name: "가입하기" }).click();
  // 이메일 칸은 로그인 화면에도 있어서, 가입 화면으로 바뀐 뒤에 입력한다
  await expect(page.getByRole("button", { name: "가입하고 시작하기" })).toBeVisible();
  await page.getByLabel("이메일").fill(`${crypto.randomUUID()}@example.com`);
  await page.getByLabel("닉네임").fill(nickname);
  await page.getByLabel("비밀번호").fill("correct-horse");
  await page.getByRole("button", { name: "가입하고 시작하기" }).click();
}

test("방을 만들고 초대 링크로 친구가 들어온다", async ({ page, browser }) => {
  await page.goto("/");
  await signUp(page, "방장");
  await page.getByLabel("새 방 이름").fill("금요일 강남역");
  await page.getByRole("button", { name: "만들기" }).click();
  await expect(page.getByRole("heading", { name: "금요일 강남역" })).toBeVisible();
  const link = await page.getByText(/\/join\//).innerText();

  // 친구는 로그인 전이라 가입을 거쳐 초대 화면으로 돌아온다
  const friendContext = await browser.newContext();
  const friend = await friendContext.newPage();
  await friend.goto(link);
  await signUp(friend, "친구");
  await friend.getByRole("button", { name: "들어가기" }).click();
  await expect(friend.getByRole("list", { name: "참여자" })).toContainText("친구 (나)");

  // 새로고침해도 로그인이 유지되고 친구가 보인다
  await page.reload();
  await expect(page.getByRole("list", { name: "참여자" })).toContainText("친구");

  // 방장이 방을 없애면 친구는 더 볼 수 없다
  page.once("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "방 없애기" }).click();
  await expect(page.getByText("아직 방이 없어요")).toBeVisible();
  await friend.reload();
  await expect(friend.getByRole("heading", { name: "페이지를 찾을 수 없습니다" })).toBeVisible();
  await friendContext.close();
});

test("로그아웃하면 방 목록을 볼 수 없다", async ({ page }) => {
  await page.goto("/");
  await signUp(page, "민");
  await page.getByRole("button", { name: "로그아웃" }).click();
  await expect(page).toHaveURL(/\/login/);
  await page.goto("/");
  await expect(page).toHaveURL(/\/login/);
});
