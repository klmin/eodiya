import { expect, test } from "@playwright/test";
import { signUp } from "./sign-up";

// 푸시는 따로 떼어낸 서비스다. gateway 가 세션을 신원으로 바꿔 넘기는 길까지 본다
test("로그인한 동안에만 이 기기의 알림을 켤 수 있다", async ({ page }) => {
  const subscribe = async (csrf = true) => {
    // 로그인·로그아웃하면 CSRF 토큰이 바뀐다. 화면(lib/api/client.ts)처럼 조회로 새 것을 받는다
    await page.request.get("/api/me");
    const cookies = await page.context().cookies();
    const token = cookies.find((it) => it.name === "XSRF-TOKEN")?.value ?? "";
    const response = await page.request.put("/api/me/push-subscription", {
      headers: csrf ? { "X-XSRF-TOKEN": token } : {},
      data: {
        endpoint: `https://fcm.googleapis.com/fcm/send/${crypto.randomUUID()}`,
        p256dh: Buffer.alloc(65).toString("base64url"),
        auth: Buffer.alloc(16).toString("base64url"),
      },
    });
    return response.status();
  };

  await page.goto("/");
  await signUp(page, "알림");
  const logout = page.getByRole("button", { name: "로그아웃" });
  await expect(logout).toBeVisible();
  expect(await subscribe()).toBe(204);
  expect(await subscribe(false)).toBe(403);

  await logout.click();
  await expect(page).toHaveURL(/\/login/);
  expect(await subscribe()).toBe(401);
});
