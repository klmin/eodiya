import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { renderWithQuery } from "@/test/render";

import { App } from "./app";

const ME = { id: "019b0000-0000-7000-8000-000000000001", email: "a@b.c", nickname: "민" };
const FRIEND = "019b0000-0000-7000-8000-000000000002";
const ROOM_ID = "019b0000-0000-7000-8000-0000000000aa";
const CODE = "abcdefghijklmnopqrstuv";
const ROOM = {
  id: ROOM_ID,
  name: "우리 가족",
  ownerId: FRIEND,
  inviteCode: CODE,
  participants: [
    { memberId: FRIEND, nickname: "친구" },
    { memberId: ME.id, nickname: "민" },
  ],
};

// "메서드 경로" -> 응답. 없는 경로는 404
function stubApi(routes: Record<string, () => Response>) {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const route = routes[`${init?.method ?? "GET"} ${url}`];
    return route ? route() : Response.json({ detail: "없음" }, { status: 404 });
  });
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}
const loggedIn = { "GET /api/me": () => Response.json(ME) };
const guest = { "GET /api/me": () => Response.json({}, { status: 401 }) };
const path = () => screen.getByTestId("location").textContent;

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=t";
});
afterEach(() => {
  vi.unstubAllGlobals();
});

describe("App 경로", () => {
  it("로그인하지 않고 초대 링크를 열면 로그인한 뒤 초대 화면으로 돌아온다", async () => {
    stubApi({
      ...guest,
      "POST /api/session": () => Response.json(ME),
      [`GET /api/invitations/${CODE}`]: () =>
        Response.json({ roomName: "우리 가족", ownerNickname: "친구", participantCount: 1 }),
    });
    renderWithQuery(<App />, { route: `/join/${CODE}` });

    await userEvent.type(await screen.findByLabelText("이메일"), "a@b.c");
    await userEvent.type(screen.getByLabelText("비밀번호"), "correct-horse");
    await userEvent.click(screen.getByRole("button", { name: "로그인" }));

    expect(await screen.findByRole("heading", { name: "우리 가족" })).toBeInTheDocument();
    expect(path()).toBe(`/join/${CODE}`);
  });

  it("로그인에 실패하면 이메일은 남기고 오류를 보여 준다", async () => {
    stubApi({
      ...guest,
      "POST /api/session": () =>
        Response.json({ detail: "이메일이나 비밀번호가 맞지 않습니다." }, { status: 401 }),
    });
    renderWithQuery(<App />, { route: "/login" });

    await userEvent.type(await screen.findByLabelText("이메일"), "a@b.c");
    await userEvent.type(screen.getByLabelText("비밀번호"), "wrong");
    await userEvent.click(screen.getByRole("button", { name: "로그인" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("맞지 않습니다");
    expect(screen.getByLabelText("이메일")).toHaveValue("a@b.c");
  });

  it("초대 링크로 들어가면 방 화면으로 간다", async () => {
    stubApi({
      ...loggedIn,
      [`GET /api/invitations/${CODE}`]: () =>
        Response.json({ roomName: "우리 가족", ownerNickname: "친구", participantCount: 1 }),
      [`POST /api/invitations/${CODE}/participants`]: () => Response.json(ROOM),
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
    });
    renderWithQuery(<App />, { route: `/join/${CODE}` });

    await userEvent.click(await screen.findByRole("button", { name: "들어가기" }));

    expect(await screen.findByText("참여자 2명")).toBeInTheDocument();
    expect(path()).toBe(`/rooms/${ROOM_ID}`);
  });

  it("방장이 아니면 방 없애기와 링크 새로 만들기가 없다", async () => {
    stubApi({ ...loggedIn, [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM) });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });

    expect(await screen.findByRole("button", { name: "방 나가기" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "방 없애기" })).toBeNull();
    expect(screen.queryByRole("button", { name: "링크 새로 만들기" })).toBeNull();
  });

  it("방 id 형태가 아니면 백엔드에 묻지 않고 찾을 수 없다고 보여 준다", async () => {
    const fetchMock = stubApi(loggedIn);
    renderWithQuery(<App />, { route: "/rooms/..%2Fme" });

    expect(
      await screen.findByRole("heading", { name: "페이지를 찾을 수 없습니다" }),
    ).toBeInTheDocument();
    expect(fetchMock.mock.calls.map((c) => c[0])).toEqual(["/api/me"]);
  });

  it("없는 경로는 찾을 수 없다고 보여 준다", () => {
    stubApi(guest);
    renderWithQuery(<App />, { route: "/no-such-page" });

    expect(screen.getByRole("heading", { name: "페이지를 찾을 수 없습니다" })).toBeInTheDocument();
  });
});
