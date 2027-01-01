import { expect, test } from "@playwright/test";

test("로그인하지 않아도 소개를 읽고 시작할 수 있다", async ({ page }) => {
  await page.goto("/login");
  await page.getByRole("link", { name: "어떤 서비스인가요?" }).click();
  await expect(page).toHaveURL("/about");
  await expect(page.getByRole("heading", { level: 1 })).toContainText("서로 켠 사람끼리");
  // 앱의 코드도 남의 코드도 돌지 않는다
  await expect(page.locator("script")).toHaveCount(0);

  for (const name of ["이용약관", "위치정보 이용약관", "개인정보 처리방침"]) {
    await page.getByRole("link", { name, exact: true }).click();
    await expect(page.getByRole("heading", { name, level: 1 })).toBeVisible();
    await page.goto("/about");
  }
  await page.getByRole("link", { name: "시작하기", exact: true }).click();
  await expect(page.getByRole("button", { name: "로그인하고 시작하기" })).toBeVisible();
});

test("검색에는 소개만 나오고 초대 링크는 나오지 않는다", async ({ request, baseURL }) => {
  const robotsTag = async (path: string) => (await request.get(path)).headers()["x-robots-tag"];
  expect(await robotsTag("/about")).toBeUndefined();
  for (const path of ["/", "/login", "/join/abcdefghijklmnopqrstuv", "/rooms/1"]) {
    expect(await robotsTag(path)).toBe("noindex");
  }
  expect(await (await request.get("/robots.txt")).text()).toContain(
    `Sitemap: ${baseURL}/sitemap.xml`,
  );
  expect(await (await request.get("/sitemap.xml")).text()).toContain(`<loc>${baseURL}/about</loc>`);
});
