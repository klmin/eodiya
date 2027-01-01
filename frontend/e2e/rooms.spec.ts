import { expect, type Page, test } from "@playwright/test";

import { login, signUp } from "./sign-up";

// 루트 compose 의 Mailpit. 신고 메일이 밖으로 나가지 않고 여기에 모인다
const MAILPIT = `http://localhost:${process.env.MAILPIT_PORT ?? 8025}`;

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

  // 방장이 이름을 바꾸면 친구의 열린 화면에도 바로 보인다
  await page.getByRole("button", { name: "이름 바꾸기" }).click();
  await page.getByLabel("방 이름").fill("토요일 홍대");
  await page.getByRole("button", { name: "저장" }).click();
  await expect(friend.getByRole("heading", { name: "토요일 홍대" })).toBeVisible();
  await friend.getByRole("button", { name: "알림 끄기" }).click();
  await expect(friend.getByRole("button", { name: "알림 켜기" })).toBeVisible();

  // 약속을 정하면 친구의 열린 화면에도 보이고, 곧 시작하면 공유를 켤지 묻는다
  const soon = new Date(Date.now() + 10 * 60_000);
  const local = new Date(soon.getTime() - soon.getTimezoneOffset() * 60_000);
  await page.getByRole("button", { name: "약속 정하기" }).click();
  await page.getByLabel("만날 곳").fill("홍대입구역 9번 출구");
  await page.getByLabel("만날 시각").fill(local.toISOString().slice(0, 16));
  await page.getByRole("button", { name: "매주" }).click();
  await page.getByRole("button", { name: "정하기", exact: true }).click();
  const friendAppointment = friend.getByRole("region", { name: "약속" });
  await expect(friendAppointment).toContainText("홍대입구역 9번 출구");
  await expect(friendAppointment).toContainText("위치를 공유할까요?");
  await friend.getByRole("button", { name: "못 가요" }).click();
  await expect(page.getByRole("list", { name: "약속에 오는 사람" })).toContainText("못 가요: 친구");
  await expect(friendAppointment).not.toContainText("위치를 공유할까요?");
  // 이번만 건너뛰면 다음 주 것이 되고 다시 묻는다
  await expect(friendAppointment).toContainText("매주");
  friend.once("dialog", (dialog) => dialog.accept());
  await friend.getByText("약속 바꾸기·취소").click();
  await friend.getByRole("button", { name: "이번만 건너뛰기" }).click();
  await expect(page.getByRole("list", { name: "약속에 오는 사람" })).not.toContainText("못 가요");
  friend.once("dialog", (dialog) => dialog.accept());
  await friend.getByRole("button", { name: "약속 취소" }).click();
  await expect(page.getByRole("button", { name: "약속 정하기" })).toBeVisible();

  // 투표를 열면 친구도 고르고, 마치면 결과가 대화에 남는다
  await page.getByRole("button", { name: "투표 열기" }).click();
  await page.getByLabel("물어볼 말").fill("뭐 먹을까");
  await page.getByLabel("고를 것 1", { exact: true }).fill("국밥");
  await page.getByLabel("고를 것 2", { exact: true }).fill("피자");
  await page.getByRole("button", { name: "열기", exact: true }).click();
  await friend.getByRole("checkbox", { name: /피자/ }).click();
  const poll = page.getByRole("region", { name: "투표" });
  await expect(poll).toContainText("친구", { timeout: 15_000 });
  page.once("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "투표 마치기" }).click();
  await expect(friend.getByRole("log")).toContainText("피자 1명");
  // 결과에서 가장 많이 고른 것을 약속 장소로 쓴다
  await friend.getByRole("button", { name: "피자 약속 장소로" }).click();
  await expect(friend.getByLabel("만날 곳")).toHaveValue("피자");
  await friend.getByLabel("만날 시각").fill(local.toISOString().slice(0, 16));
  await friend.getByRole("button", { name: "정하기", exact: true }).click();
  await expect(page.getByRole("region", { name: "약속" })).toContainText("피자");

  // 방장이 방을 없애면 친구는 더 볼 수 없다
  page.once("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "방 없애기" }).click();
  await expect(page.getByText("아직 방이 없어요")).toBeVisible();
  await friend.reload();
  await expect(friend.getByRole("heading", { name: "페이지를 찾을 수 없습니다" })).toBeVisible();
  await friendContext.close();
});

test("서로 켠 동안에만 위치가 보인다", async ({ browser }) => {
  const at = (latitude: number) => ({
    permissions: ["geolocation"],
    geolocation: { latitude, longitude: 127.0276 },
  });
  const ownerContext = await browser.newContext(at(37.4979));
  const friendContext = await browser.newContext(at(37.5005));
  const owner = await ownerContext.newPage();
  const friend = await friendContext.newPage();
  // 지도 타일은 외부라 확인하지 않지만, 번들에서 워커를 못 찾으면 지도가 빈 화면이 된다
  const workerErrors: string[] = [];
  owner.on("console", (m) => {
    if (m.text().includes("Worker failed to load")) workerErrors.push(m.text());
  });
  await owner.goto("/");
  await signUp(owner, "방장");
  await owner.getByLabel("새 방 이름").fill("귀가");
  await owner.getByRole("button", { name: "만들기" }).click();
  await friend.goto(await owner.getByText(/\/join\//).innerText());
  await signUp(friend, "친구");
  await friend.getByRole("button", { name: "들어가기" }).click();

  // 새로고침하지 않아도 친구가 들어온 것이 보인다
  const friendRow = owner.getByRole("listitem").filter({ hasText: "친구" });
  await expect(friendRow).toContainText("공유 꺼짐");

  await friend.getByRole("button", { name: "오늘까지" }).click();
  await expect(friend.getByText("방 1곳에 위치 공유 중")).toBeVisible();
  await expect(friendRow).toContainText("공유 중");

  await owner.getByRole("button", { name: "1시간" }).click();
  await expect(friendRow).toContainText("방금 위치 확인");

  // 날씨와 장소는 밖의 서비스라 확인하지 않는다
  await owner.getByRole("button", { name: "중간 지점 찾기" }).click();
  await expect(owner.getByRole("heading", { name: "2명의 중간 지점" })).toBeVisible();

  await friend.getByRole("button", { name: "모두 끄기" }).click();
  await expect(friendRow).toContainText("공유 꺼짐");
  await expect(owner.getByRole("heading", { name: "2명의 중간 지점" })).toBeHidden();
  const map = owner.getByRole("region", { name: "지도" });
  await expect(map).toBeVisible();

  // 지도의 가운데(둘의 중간이었던 곳)를 목적지로 정하고 그리로 가면, 방에 알리고 공유가 꺼진다
  await owner.getByRole("button", { name: "목적지 정하기" }).click();
  await map.click();
  await expect(map.getByText("🏁 목적지")).toBeVisible();
  // 도착 예정은 누를 때만 방에 알린다
  await owner.getByRole("button", { name: "걸어서 5분쯤" }).click();
  await expect(friend.getByRole("log")).toContainText("쯤 도착할 것 같아요. (걸어서)");
  await ownerContext.setGeolocation({ latitude: 37.4992, longitude: 127.0276 });
  await expect(friend.getByRole("log")).toContainText("도착했어요", { timeout: 15_000 });
  await expect(map).toBeHidden();
  expect(workerErrors).toEqual([]);
  await ownerContext.close();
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

test("새로고침 없이 대화하고, 들어오기 전 대화는 보이지 않는다", async ({ page, browser }) => {
  const send = async (from: Page, text: string) => {
    await from.getByLabel("메시지").fill(text);
    await from.getByLabel("메시지").press("Enter");
  };
  await page.goto("/");
  await signUp(page, "방장");
  await page.getByLabel("새 방 이름").fill("가족");
  await page.getByRole("button", { name: "만들기" }).click();
  await send(page, "혼잣말");
  await expect(page.getByRole("log")).toContainText("혼잣말");

  const friendContext = await browser.newContext();
  const friend = await friendContext.newPage();
  await friend.goto(await page.getByText(/\/join\//).innerText());
  await signUp(friend, "친구");
  await friend.getByRole("button", { name: "들어가기" }).click();

  await expect(friend.getByText("아직 대화가 없어요")).toBeVisible();
  await send(friend, "어디야?");
  await expect(page.getByRole("log")).toContainText("어디야?");
  await send(page, "다 왔어");
  await expect(friend.getByRole("log")).toContainText("다 왔어");
  await expect(friend.getByRole("log")).not.toContainText("혼잣말");

  // 친구의 화면이 열려 있으므로 바로 읽은 것으로 보인다
  await expect(
    page.getByRole("listitem").filter({ hasText: "다 왔어" }).getByText("읽음", { exact: true }),
  ).toBeVisible();

  // 답장에는 원래 메시지가 같이 보인다
  await friend
    .getByRole("listitem")
    .filter({ hasText: "다 왔어" })
    .getByRole("button", { name: "답장" })
    .click();
  await send(friend, "나도");
  await expect(page.getByRole("log")).toContainText("방장: 다 왔어");

  await friend.getByRole("button", { name: "대화 찾기" }).click();
  await friend.getByLabel("찾을 말").fill("왔어");
  await friend.getByLabel("찾을 말").press("Enter");
  await expect(friend.getByRole("list", { name: "찾은 대화" })).toContainText("다 왔어");

  // 공지로 걸면 다른 사람에게도 바로 보인다
  await friend
    .getByRole("listitem")
    .filter({ hasText: "다 왔어" })
    .getByRole("button", { name: "공지" })
    .first()
    .click();
  const notice = page.getByRole("region", { name: "공지" });
  await expect(notice).toContainText("다 왔어");

  // 반응은 메시지를 남기지 않고 상대의 화면에 바로 보인다
  const theirs = friend
    .getByRole("log")
    .getByRole("listitem")
    .filter({ hasText: "다 왔어" })
    .first();
  await theirs.getByRole("button", { name: "반응" }).click();
  await theirs.getByRole("button", { name: "확인" }).click();
  await expect(page.getByRole("button", { name: "확인: 친구" })).toHaveText("👌 1");

  // 고치면 상대의 화면과 공지에서도 바뀐다
  const mine = page.getByRole("log").getByRole("listitem").filter({ hasText: "다 왔어" }).first();
  await mine.getByRole("button", { name: "고치기" }).click();
  await page.getByLabel("고칠 글").fill("다 왔어요");
  await page.getByRole("button", { name: "고치기", exact: true }).last().click();
  await expect(friend.getByRole("log")).toContainText("다 왔어요");
  await expect(friend.getByText(/ · 고침/)).toBeVisible();
  await expect(notice).toContainText("다 왔어요");

  // 지우면 친구의 열린 화면에서도, 답장과 찾은 것, 공지에서도 사라진다
  page.once("dialog", (dialog) => dialog.accept());
  await page
    .getByRole("listitem")
    .filter({ hasText: "다 왔어" })
    .getByRole("button", { name: "지우기" })
    .click();
  await expect(friend.getByRole("log")).toContainText("지운 메시지예요.");
  await expect(friend.getByRole("log")).not.toContainText("다 왔어");
  await expect(friend.getByText("찾는 말이 있는 대화가 없어요.")).toBeVisible();
  await expect(notice).toBeHidden();

  // 사진은 줄여서 보내고, 친구에게도 바로 보인다
  await page.getByLabel("보낼 사진").setInputFiles("public/icons/icon-512.png");
  await page.getByRole("button", { name: "사진 보내기" }).click();
  const photo = friend.getByRole("img", { name: "방장 사진" });
  await expect(photo).toBeVisible();
  await expect
    .poll(() => photo.evaluate((img: HTMLImageElement) => img.naturalWidth))
    .toBeGreaterThan(0);
  await friend.getByRole("button", { name: "사진 모아 보기" }).click();
  await expect(
    friend.getByRole("list", { name: "모은 사진" }).getByRole("img", { name: /^방장 사진/ }),
  ).toBeVisible();

  await friend.getByRole("link", { name: "← 내 방" }).click();
  await expect(friend.getByRole("link", { name: "가족" })).toBeVisible();
  await expect(friend.getByRole("img", { name: /안 읽은 메시지/ })).toBeHidden();
  await send(page, "어디쯤이야?");
  await expect(page.getByRole("log")).toContainText("어디쯤이야?");
  await friend.reload();
  await expect(friend.getByRole("img", { name: "안 읽은 메시지 1개" })).toBeVisible();
  await expect(friend.getByRole("link", { name: "가족" })).toContainText("방장: 어디쯤이야?");
  await friend.getByRole("link", { name: "가족" }).click();
  await expect(friend.getByRole("log")).toContainText("어디쯤이야?");
  await friend.getByRole("link", { name: "← 내 방" }).click();
  await expect(friend.getByRole("img", { name: /안 읽은 메시지/ })).toBeHidden();
  await friendContext.close();
});

test("찾은 메시지를 누르면 멀리 떨어져 있어도 그 자리로 간다", async ({ page }) => {
  await page.goto("/");
  await signUp(page, "민");
  await page.getByLabel("새 방 이름").fill("긴 대화");
  await page.getByRole("button", { name: "만들기" }).click();
  await expect(page.getByLabel("메시지")).toBeVisible();
  // 한 번에 읽는 50개보다 멀리 떨어지게 한다
  await page.evaluate(async () => {
    const token = document.cookie.match(/XSRF-TOKEN=([^;]+)/)![1]!;
    for (let n = 1; n <= 55; n++) {
      await fetch(`/api${location.pathname}/messages`, {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": token },
        body: JSON.stringify({ text: n === 2 ? "강남역 2번 출구" : `대화 ${n}` }),
      });
    }
  });
  await page.reload();
  const log = page.getByRole("log");
  await expect(log).toContainText("대화 55");
  await expect(log).not.toContainText("강남역");

  await page.getByRole("button", { name: "대화 찾기" }).click();
  await page.getByLabel("찾을 말").fill("출구");
  await page.getByLabel("찾을 말").press("Enter");
  await page.getByRole("button", { name: "대화에서 보기" }).click();
  await expect(log.getByText("강남역 2번 출구")).toBeInViewport();
  await expect(log).not.toContainText("대화 55");

  // 이어 붙여도 보던 자리에 머문다
  await page.getByRole("button", { name: "다음 대화 보기" }).click();
  await expect(log).toContainText("대화 55");
  await expect(log.getByText("대화 22", { exact: true })).toBeInViewport();
  await expect(log.getByText("대화 55", { exact: true })).not.toBeInViewport();

  await page.getByRole("button", { name: "최근 대화로" }).click();
  await expect(log.getByText("대화 55", { exact: true })).toBeInViewport();
});

test("방장이 내보내면 바로 방에서 빠지고 예전 링크로 돌아오지 못한다", async ({
  page,
  browser,
}) => {
  await page.goto("/");
  await signUp(page, "방장");
  await page.getByLabel("새 방 이름").fill("모임");
  await page.getByRole("button", { name: "만들기" }).click();
  const link = await page.getByText(/\/join\//).innerText();
  const friendContext = await browser.newContext();
  const friend = await friendContext.newPage();
  await friend.goto(link);
  await signUp(friend, "친구");
  await friend.getByRole("button", { name: "들어가기" }).click();
  await expect(friend.getByRole("list", { name: "참여자" })).toContainText("친구 (나)");
  await expect(friend.getByRole("button", { name: /내보내기/ })).toHaveCount(0);

  page.once("dialog", (dialog) => dialog.accept());
  await page.getByText("친구 관리").click();
  await page.getByRole("button", { name: "친구 내보내기" }).click();

  await expect(page.getByRole("list", { name: "참여자" })).not.toContainText("친구");
  await expect(friend.getByRole("heading", { name: "페이지를 찾을 수 없습니다" })).toBeVisible();
  await friend.goto(link);
  await expect(friend.getByText("초대 링크가 바뀌었거나 방이 없어졌어요.")).toBeVisible();
  await expect(page.getByText(/\/join\//)).not.toHaveText(link);
  await friendContext.close();
});

test("차단하면 메시지가 가려지고, 계정 화면에서 풀 수 있다", async ({ page, browser }) => {
  await page.goto("/");
  await signUp(page, "방장");
  await page.getByLabel("새 방 이름").fill("동호회");
  await page.getByRole("button", { name: "만들기" }).click();
  const friendContext = await browser.newContext();
  const friend = await friendContext.newPage();
  await friend.goto(await page.getByText(/\/join\//).innerText());
  await signUp(friend, "친구");
  await friend.getByRole("button", { name: "들어가기" }).click();
  await friend.getByLabel("메시지").fill("안녕하세요");
  await friend.getByLabel("메시지").press("Enter");
  const log = page.getByRole("log");
  await expect(log).toContainText("안녕하세요");

  // 신고하면 운영자의 메일로 내용이 간다. 상대에게는 아무것도 보이지 않는다
  await log.getByRole("button", { name: "신고" }).click();
  await page.getByRole("button", { name: "광고·도배" }).click();
  await page.getByRole("button", { name: "신고하기" }).click();
  await expect(page.getByText("신고를 보냈어요.")).toBeVisible();
  const roomId = new URL(page.url()).pathname.split("/").at(-1);
  await expect
    .poll(
      async () => {
        const found = await page.request.get(`${MAILPIT}/api/v1/search?query=${roomId}`);
        return (await found.json()).messages.map((mail: { Subject: string }) => mail.Subject);
      },
      { timeout: 20_000 },
    )
    .toEqual(["[어디야] 신고: 광고·도배"]);

  // 운영자는 화면에서 신고를 보고 처리를 마친다. 다른 사람에게는 그 화면이 없다
  const operatorContext = await browser.newContext();
  const operator = await operatorContext.newPage();
  await operator.goto("/operator");
  await login(operator, "operator", "운영자");
  const agreement = operator.getByRole("checkbox", { name: "모두 동의해요" });
  await expect(agreement.or(operator.getByRole("heading", { name: "운영" }))).toBeVisible();
  if (await agreement.isVisible()) {
    await agreement.check();
    await operator.getByRole("button", { name: "시작하기", exact: true }).click();
  }
  await expect(operator.getByRole("heading", { name: "운영" })).toBeVisible();
  operator.on("dialog", (dialog) => dialog.accept());
  const report = operator.getByRole("list", { name: "신고" }).getByRole("listitem").first();
  await expect(report).toContainText("방장님이 친구님을 신고했어요.");
  await expect(report).toContainText("안녕하세요");
  await report.getByRole("button", { name: "처리 끝" }).click();
  await expect(operator.getByText("처리할 신고가 없어요.")).toBeVisible();
  await expect(operator.getByRole("table", { name: "최근 2주" }).getByRole("row")).toHaveCount(15);
  await friend.goto("/operator");
  await expect(friend.getByText("페이지를 찾을 수 없습니다")).toBeVisible();
  await friend.goBack();
  await operatorContext.close();

  page.once("dialog", (dialog) => dialog.accept());
  await page.getByText("친구 관리").click();
  await page.getByRole("button", { name: "친구 차단" }).click();
  await expect(log).toContainText("차단한 사람의 메시지예요.");
  await expect(log).not.toContainText("안녕하세요");
  await friend.reload();
  await expect(friend.getByRole("log")).toContainText("안녕하세요");
  await expect(friend.getByText("차단함")).toHaveCount(0);

  await page.goto("/account");
  await page.getByRole("button", { name: "친구 차단 풀기" }).click();
  await expect(page.getByText("차단한 사람이 없어요.")).toBeVisible();
  await page.goBack();
  await expect(log).toContainText("안녕하세요");
  await friendContext.close();
});
