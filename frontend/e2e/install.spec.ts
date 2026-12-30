import { expect, test } from "@playwright/test";

test("홈 화면에 설치할 수 있는 매니페스트와 아이콘을 제공한다", async ({ page }) => {
  await page.goto("/");
  const href = await page.locator('link[rel="manifest"]').getAttribute("href");
  const response = await page.request.get(href!);
  expect(response.ok()).toBe(true);
  const manifest = (await response.json()) as { icons: { src: string; sizes: string }[] };
  expect(manifest.icons.map((i) => i.sizes)).toEqual(
    expect.arrayContaining(["192x192", "512x512"]),
  );

  // 없는 파일에도 index.html 이 200 으로 오므로, 이미지로 읽히는지와 실제 크기까지 본다
  const appleIcon = await page.locator('link[rel="apple-touch-icon"]').getAttribute("href");
  const icons = [...manifest.icons, { src: appleIcon!, sizes: "180x180" }];
  for (const { src, sizes } of icons) {
    const width = await page.evaluate(async (url) => {
      const image = new Image();
      image.src = url;
      await image.decode();
      return image.naturalWidth;
    }, src);
    expect(`${width}x${width}`).toBe(sizes);
  }

  // 브라우저가 보는 설치 불가 사유가 없어야 한다
  const devtools = await page.context().newCDPSession(page);
  const { installabilityErrors } = await devtools.send("Page.getInstallabilityErrors");
  expect(installabilityErrors.filter((e) => e.errorId !== "in-incognito")).toEqual([]);
});
