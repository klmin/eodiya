import { act, fireEvent, screen } from "@testing-library/react";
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
const loggedIn = {
  "GET /api/me": () => Response.json(ME),
  "GET /api/me/sharings": () => Response.json({ sharings: [] }),
};
const guest = { "GET /api/me": () => Response.json({}, { status: 401 }) };
const path = () => screen.getByTestId("location").textContent;

vi.mock("@/features/location/room-map", () => ({
  default: ({ people }: { people: { name: string }[] }) => (
    <div data-testid="map">{people.map((p) => p.name).join()}</div>
  ),
}));

class FakeSocket {
  static last: FakeSocket;
  onmessage: ((e: { data: string }) => void) | null = null;
  onclose: ((e: { code: number }) => void) | null = null;
  close = vi.fn();
  constructor(readonly url: string) {
    FakeSocket.last = this;
  }
  push(live: object) {
    act(() => this.onmessage?.({ data: JSON.stringify(live) }));
  }
}

beforeEach(() => {
  vi.stubGlobal("WebSocket", FakeSocket);
  document.cookie = "XSRF-TOKEN=t";
});
afterEach(() => {
  vi.unstubAllGlobals();
});

const bodies = (fetchMock: ReturnType<typeof stubApi>, method: string) =>
  fetchMock.mock.calls
    .filter(([, init]) => init?.method === method)
    .map(([, init]) => JSON.parse(String(init?.body)) as unknown);

describe("위치 공유가 이어지는 조건", () => {
  const sharing = () => Response.json({ sharings: [{ roomId: ROOM_ID }] });
  const stubPosition = () => {
    const clearWatch = vi.fn();
    const watchPosition = vi.fn((onPosition: PositionCallback) => {
      const coords = { latitude: 37.5, longitude: 127, accuracy: 10 };
      setTimeout(() => onPosition({ coords } as GeolocationPosition));
      return 1;
    });
    vi.stubGlobal("navigator", { userAgent: "test", geolocation: { watchPosition, clearWatch } });
    return { watchPosition, clearWatch };
  };

  it("로그인 확인이 잠깐 실패해도 끊기지 않는다", async () => {
    const { watchPosition, clearWatch } = stubPosition();
    let me = () => Response.json(ME);
    stubApi({
      "GET /api/me": () => me(),
      "GET /api/me/sharings": sharing,
      "PUT /api/me/location": () => new Response(null, { status: 204 }),
    });
    const { queryClient, unmount } = renderWithQuery(<App />);
    await screen.findByText("📡 방 1곳에 위치 공유 중");

    me = () => Response.json({}, { status: 502 });
    await act(async () => {
      await queryClient.refetchQueries({ queryKey: ["me"] });
      // 결과는 다음 틱에 화면으로 간다
      await new Promise((resolve) => setTimeout(resolve, 20));
    });

    expect(queryClient.getQueryState(["me"])?.status).toBe("error");
    expect(screen.getByText("📡 방 1곳에 위치 공유 중")).toBeInTheDocument();
    expect(watchPosition).toHaveBeenCalledTimes(1);
    expect(clearWatch).not.toHaveBeenCalled();
    unmount();
  });

  it("로그인이 끝났으면 위치를 더 읽지 않는다", async () => {
    const { clearWatch } = stubPosition();
    let loggedOut = false;
    stubApi({
      ...loggedIn,
      "GET /api/me/sharings": () => (loggedOut ? Response.json({}, { status: 401 }) : sharing()),
      "PUT /api/me/location": () => {
        loggedOut = true;
        return Response.json({}, { status: 401 });
      },
    });
    renderWithQuery(<App />);

    await vi.waitFor(() => expect(clearWatch).toHaveBeenCalled());
    expect(screen.queryByText("📡 방 1곳에 위치 공유 중")).not.toBeInTheDocument();
  });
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

  const getCode = async (route: string) => {
    renderWithQuery(<App />, { route });
    await userEvent.type(await screen.findByLabelText("이메일"), "a@b.c");
    await userEvent.click(screen.getByRole("button", { name: "인증 코드 받기" }));
    await userEvent.type(await screen.findByLabelText("인증 코드"), "12345678");
  };
  const sent = (fetchMock: ReturnType<typeof stubApi>, url: string) =>
    JSON.parse(
      String(fetchMock.mock.calls.find(([called]) => called === url)?.[1]?.body),
    ) as object;
  const noContent = () => new Response(null, { status: 204 });

  it("가입한 뒤 자동 로그인만 실패하면 가입은 끝났다고 알린다", async () => {
    const fetchMock = stubApi({
      ...guest,
      "POST /api/email-codes": noContent,
      "POST /api/members": () => Response.json(ME, { status: 201 }),
      "POST /api/session": () =>
        Response.json({ detail: "요청이 너무 많습니다." }, { status: 429 }),
    });
    await getCode("/signup");
    await userEvent.type(screen.getByLabelText("닉네임"), "민");
    await userEvent.type(screen.getByLabelText("비밀번호"), "correct-horse");
    await userEvent.click(screen.getByRole("button", { name: "가입하고 시작하기" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("가입은 끝났어요");
    expect(sent(fetchMock, "/api/email-codes")).toEqual({ email: "a@b.c", purpose: "SIGN_UP" });
    expect(sent(fetchMock, "/api/members")).toEqual({
      email: "a@b.c",
      code: "12345678",
      nickname: "민",
      password: "correct-horse",
    });
  });

  it("코드로 비밀번호를 바꾸면 바로 로그인하고, 코드가 틀리면 쓴 값을 남긴다", async () => {
    let wrong = true;
    const fetchMock = stubApi({
      ...guest,
      "GET /api/rooms": () => Response.json({ rooms: [] }),
      "GET /api/me/sharings": () => Response.json({ sharings: [] }),
      "POST /api/email-codes": noContent,
      "POST /api/password-resets": () =>
        wrong ? Response.json({ detail: "코드가 틀림" }, { status: 400 }) : noContent(),
      "POST /api/session": () => Response.json(ME),
    });
    await getCode("/reset-password");
    await userEvent.type(screen.getByLabelText("새 비밀번호"), "new-password");
    await userEvent.click(screen.getByRole("button", { name: "비밀번호 바꾸기" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("코드가 틀림");
    expect(screen.getByLabelText("인증 코드")).toHaveValue("12345678");

    wrong = false;
    await userEvent.type(screen.getByLabelText("새 비밀번호"), "new-password");
    await userEvent.click(screen.getByRole("button", { name: "비밀번호 바꾸기" }));

    await vi.waitFor(() => expect(path()).toBe("/"));
    expect(sent(fetchMock, "/api/password-resets")).toEqual({
      email: "a@b.c",
      code: "12345678",
      newPassword: "new-password",
    });
  });

  it("이미 받은 코드는 새로 요청하지 않고 입력한다", async () => {
    const fetchMock = stubApi(guest);
    renderWithQuery(<App />, { route: "/reset-password" });
    await userEvent.type(await screen.findByLabelText("이메일"), "a@b.c");
    await userEvent.click(screen.getByRole("button", { name: "이미 코드를 받았어요" }));

    expect(await screen.findByLabelText("인증 코드")).toBeInTheDocument();
    expect(screen.getByLabelText("이메일")).toHaveValue("a@b.c");
    expect(fetchMock.mock.calls.some(([url]) => url === "/api/email-codes")).toBe(false);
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
    expect(fetchMock.mock.calls.map((c) => c[0])).not.toContainEqual(
      expect.stringContaining("/api/rooms"),
    );
  });

  it("없는 경로는 찾을 수 없다고 보여 준다", () => {
    stubApi(guest);
    renderWithQuery(<App />, { route: "/no-such-page" });

    expect(screen.getByRole("heading", { name: "페이지를 찾을 수 없습니다" })).toBeInTheDocument();
  });
});

describe("방의 위치 공유", () => {
  const location = (expiresInMs: number) => ({
    latitude: 37.5,
    longitude: 127,
    accuracy: 5,
    receivedAt: new Date().toISOString(),
    expiresAt: new Date(Date.now() + expiresInMs).toISOString(),
  });
  const openRoomPage = async () => {
    stubApi({ ...loggedIn, [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM) });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    await screen.findByText("참여자 2명");
  };

  it("내가 켜지 않았으면 지도 없이 누가 켰는지만 보여 준다", async () => {
    await openRoomPage();
    FakeSocket.last.push({
      sharing: false,
      participants: [
        { memberId: FRIEND, sharing: true },
        { memberId: ME.id, sharing: false },
      ],
    });

    expect(screen.getByText("공유 중")).toBeInTheDocument();
    expect(screen.queryByTestId("map")).toBeNull();
    expect(screen.getByRole("button", { name: "1시간" })).toBeInTheDocument();
  });

  it("서로 켜면 지도에 보이고, 만료된 위치는 다음 소식이 없어도 사라진다", async () => {
    await openRoomPage();
    FakeSocket.last.push({
      sharing: true,
      participants: [
        { memberId: FRIEND, sharing: true, location: location(1_500) },
        { memberId: ME.id, sharing: true, location: location(60_000) },
      ],
    });

    expect(await screen.findByTestId("map")).toHaveTextContent("친구,민");
    await vi.waitFor(() => expect(screen.getByTestId("map")).toHaveTextContent(/^민$/), 4_000);
  });

  it("공유 중이면 어느 화면에서든 표시하고 한 번에 끌 수 있다", async () => {
    let sharings = [{ roomId: ROOM_ID }];
    const fetchMock = stubApi({
      ...loggedIn,
      "GET /api/me/sharings": () => Response.json({ sharings }),
      "GET /api/rooms": () => Response.json({ rooms: [] }),
      [`DELETE /api/rooms/${ROOM_ID}/sharing`]: () => {
        sharings = [];
        return new Response(null, { status: 204 });
      },
    });
    const clearWatch = vi.fn();
    vi.stubGlobal("navigator", { geolocation: { watchPosition: () => 7, clearWatch } });
    renderWithQuery(<App />, { route: "/" });

    expect(await screen.findByText(/방 1곳에 위치 공유 중/)).toBeInTheDocument();
    screen.getByRole("button", { name: "모두 끄기" }).click();

    await vi.waitFor(() => expect(screen.queryByText(/위치 공유 중/)).toBeNull());
    expect(clearWatch).toHaveBeenCalledWith(7);
    expect(fetchMock).toHaveBeenCalledWith(
      `/api/rooms/${ROOM_ID}/sharing`,
      expect.objectContaining({ method: "DELETE" }),
    );
  });
});

describe("방 설정", () => {
  const openMyRoom = async (extra: Record<string, () => Response>, room: () => object) => {
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(room()),
      ...extra,
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    await screen.findByRole("heading", { name: "우리 가족" });
    return fetchMock;
  };

  it("방장이 이름을 바꾸고, 실패하면 쓴 이름을 남긴다", async () => {
    let fail = true;
    let room = { ...ROOM, ownerId: ME.id };
    const fetchMock = await openMyRoom(
      {
        [`PATCH /api/rooms/${ROOM_ID}`]: () => {
          if (fail) return Response.json({ detail: "잠시 후 다시" }, { status: 503 });
          room = { ...room, name: "금요일 모임" };
          return Response.json(room);
        },
      },
      () => room,
    );
    await userEvent.click(screen.getByRole("button", { name: "이름 바꾸기" }));
    const input = screen.getByLabelText("방 이름");
    await userEvent.clear(input);
    await userEvent.type(input, "금요일 모임");
    await userEvent.click(screen.getByRole("button", { name: "저장" }));
    expect(await screen.findByText("잠시 후 다시")).toBeInTheDocument();
    expect(screen.getByLabelText("방 이름")).toHaveValue("금요일 모임");

    fail = false;
    await userEvent.click(screen.getByRole("button", { name: "저장" }));

    expect(await screen.findByRole("heading", { name: "금요일 모임" })).toBeInTheDocument();
    expect(bodies(fetchMock, "PATCH")).toEqual([{ name: "금요일 모임" }, { name: "금요일 모임" }]);
  });

  it("방장이 아니면 이름을 바꿀 수 없고, 바뀐 이름은 바로 보인다", async () => {
    let room = ROOM;
    await openMyRoom({}, () => room);
    expect(screen.queryByRole("button", { name: "이름 바꾸기" })).toBeNull();

    room = { ...ROOM, name: "금요일 모임" };
    const participants = ROOM.participants.map(({ memberId }) => ({ memberId, sharing: false }));
    FakeSocket.last.push({ sharing: false, roomName: "금요일 모임", participants });

    expect(await screen.findByRole("heading", { name: "금요일 모임" })).toBeInTheDocument();
  });

  it("방장을 넘겨받으면 할 수 있는 일이 바로 보인다", async () => {
    let room = ROOM;
    await openMyRoom({}, () => room);
    expect(screen.queryByRole("button", { name: /방장 넘기기/ })).toBeNull();

    room = { ...ROOM, ownerId: ME.id };
    const participants = ROOM.participants.map(({ memberId }) => ({ memberId, sharing: false }));
    FakeSocket.last.push({ sharing: false, roomName: ROOM.name, ownerId: ME.id, participants });

    expect(await screen.findByRole("button", { name: "친구 내보내기" })).toBeInTheDocument();
  });

  it("확인한 뒤에 방장을 넘기고, 넘기면 방장의 일을 할 수 없다", async () => {
    const mine = { ...ROOM, ownerId: ME.id };
    let room = mine;
    const fetchMock = await openMyRoom(
      {
        [`PUT /api/rooms/${ROOM_ID}/owner`]: () => {
          room = ROOM;
          return Response.json(ROOM);
        },
      },
      () => room,
    );
    vi.spyOn(window, "confirm").mockReturnValueOnce(false).mockReturnValue(true);
    const button = screen.getByRole("button", { name: "친구에게 방장 넘기기" });

    await userEvent.click(button);
    expect(bodies(fetchMock, "PUT")).toEqual([]);
    await userEvent.click(button);

    await vi.waitFor(() => expect(screen.queryByRole("button", { name: /내보내기/ })).toBeNull());
    expect(bodies(fetchMock, "PUT")).toEqual([{ memberId: FRIEND }]);
  });

  it("이 방의 알림만 끈다", async () => {
    let muted = false;
    const fetchMock = await openMyRoom(
      {
        [`PUT /api/rooms/${ROOM_ID}/notifications`]: () => {
          muted = true;
          return new Response(null, { status: 204 });
        },
      },
      () => ({ ...ROOM, muted }),
    );
    await userEvent.click(screen.getByRole("button", { name: "알림 끄기" }));

    expect(await screen.findByRole("button", { name: "알림 켜기" })).toBeInTheDocument();
    expect(bodies(fetchMock, "PUT")).toEqual([{ muted: true }]);
  });
});

describe("약속", () => {
  const APPOINTMENT = `/api/rooms/${ROOM_ID}/appointment`;
  const LIVE = {
    sharing: false,
    roomName: ROOM.name,
    latestMessageSeq: 0,
    deletedMessageCount: 0,
    participants: ROOM.participants.map(({ memberId }) => ({ memberId, sharing: false })),
  };
  const inMinutes = (minutes: number) => new Date(Date.now() + minutes * 60_000).toISOString();
  const openWith = async (get: () => object | null, extra: Record<string, () => Response> = {}) => {
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${APPOINTMENT}`]: () => {
        const appointment = get();
        return Response.json(appointment ? { appointment: { answers: [], ...appointment } } : {});
      },
      ...extra,
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    await screen.findByRole("region", { name: "약속" });
    return fetchMock;
  };

  it("누가 오는지 보여 주고, 보고 있는 약속에 답한다", async () => {
    const seen = { place: "강남역", startsAt: inMinutes(20) };
    let answers = [{ memberId: FRIEND, going: true }];
    const fetchMock = await openWith(() => ({ ...seen, answers }), {
      [`PUT ${APPOINTMENT}/answer`]: () => {
        answers = [...answers, { memberId: ME.id, going: false }];
        return new Response(null, { status: 204 });
      },
    });
    const list = screen.getByRole("list", { name: "약속에 오는 사람" });
    expect(list).toHaveTextContent("가요: 친구아직: 민");

    await userEvent.click(screen.getByRole("button", { name: "못 가요" }));

    expect(await screen.findByRole("button", { name: "못 가요", pressed: true })).toBeEnabled();
    expect(list).toHaveTextContent("가요: 친구못 가요: 민");
    const [, init] = fetchMock.mock.calls.find(([, init]) => init?.method === "PUT")!;
    expect(JSON.parse(String(init?.body))).toEqual({ ...seen, going: false });
  });

  it("그사이 약속이 바뀌었으면 알려 주고 바뀐 것을 보여 준다", async () => {
    let place = "강남역";
    await openWith(() => ({ place, startsAt: inMinutes(600) }), {
      [`PUT ${APPOINTMENT}/answer`]: () => {
        place = "홍대입구역";
        return Response.json({ detail: "그사이 약속이 바뀌었어요." }, { status: 409 });
      },
    });

    await userEvent.click(screen.getByRole("button", { name: "갈게요" }));

    expect(await screen.findByText("그사이 약속이 바뀌었어요.")).toBeInTheDocument();
    expect(await screen.findByText(/홍대입구역/)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "갈게요", pressed: false })).toBeInTheDocument();
  });

  it("이 기기의 시간대로 정하고, 실패하면 쓴 것을 남긴다", async () => {
    let saved: object | null = null;
    let fail = true;
    const fetchMock = await openWith(() => saved, {
      [`PUT ${APPOINTMENT}`]: () => {
        if (fail) return Response.json({ detail: "지난 시각이에요" }, { status: 400 });
        saved = { place: "강남역", startsAt: new Date("2030-01-02T19:30").toISOString() };
        return new Response(null, { status: 204 });
      },
    });
    await userEvent.click(screen.getByRole("button", { name: "약속 정하기" }));
    await userEvent.type(screen.getByLabelText("만날 곳"), " 강남역 ");
    fireEvent.change(screen.getByLabelText("만날 시각"), { target: { value: "2030-01-02T19:30" } });
    await userEvent.click(screen.getByRole("button", { name: "정하기" }));
    expect(await screen.findByText("지난 시각이에요")).toBeInTheDocument();
    expect(screen.getByLabelText("만날 시각")).toHaveValue("2030-01-02T19:30");

    fail = false;
    await userEvent.click(screen.getByRole("button", { name: "정하기" }));

    expect(await screen.findByText("📅 강남역")).toBeInTheDocument();
    const put = fetchMock.mock.calls.findLast(([, init]) => init?.method === "PUT");
    expect(JSON.parse(String(put?.[1]?.body))).toEqual({
      ...(saved as object | null),
      timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
    });
    // 바꿀 때 같은 시각에서 시작한다
    await userEvent.click(screen.getByRole("button", { name: "약속 바꾸기" }));
    expect(screen.getByLabelText("만날 시각")).toHaveValue("2030-01-02T19:30");
  });

  it("다른 사람이 정하면 새 메시지 신호로 바로 보인다", async () => {
    let appointment: object | null = null;
    await openWith(() => appointment);
    FakeSocket.last.push(LIVE);

    appointment = { place: "홍대입구역", startsAt: inMinutes(600) };
    FakeSocket.last.push({ ...LIVE, latestMessageSeq: 1 });

    expect(await screen.findByText("📅 홍대입구역")).toBeInTheDocument();
    expect(screen.queryByText(/위치를 공유할까요/)).toBeNull();
  });

  it("고치는 사이에 다른 사람이 바꾸면 알려 준다", async () => {
    let appointment = { place: "강남역", startsAt: inMinutes(600) };
    await openWith(() => appointment);
    await userEvent.click(screen.getByRole("button", { name: "약속 바꾸기" }));
    expect(screen.queryByText(/그사이/)).toBeNull();

    appointment = { ...appointment, place: "홍대입구역" };
    FakeSocket.last.push({ ...LIVE, latestMessageSeq: 1 });

    expect(
      await screen.findByText(/그사이 다른 사람이 약속을 바꿨어요.*홍대입구역/),
    ).toBeInTheDocument();
    expect(screen.getByLabelText("만날 곳")).toHaveValue("강남역");
  });

  it("곧 시작하면 공유를 켤지 묻기만 하고, 켜져 있으면 묻지 않는다", async () => {
    const fetchMock = await openWith(() => ({ place: "강남역", startsAt: inMinutes(20) }));
    expect(screen.queryByText(/위치를 공유할까요/)).toBeNull();
    FakeSocket.last.push(LIVE);
    expect(await screen.findByText(/곧 약속이에요. 위치를 공유할까요/)).toBeInTheDocument();
    expect(fetchMock.mock.calls.filter(([, init]) => init?.method === "PUT")).toEqual([]);

    FakeSocket.last.push({ ...LIVE, sharing: true });
    await vi.waitFor(() => expect(screen.queryByText(/위치를 공유할까요/)).toBeNull());
  });

  it("취소하기 전에 묻는다", async () => {
    let appointment: object | null = { place: "강남역", startsAt: inMinutes(600) };
    const confirm = vi.fn(() => false);
    vi.stubGlobal("confirm", confirm);
    await openWith(() => appointment, {
      [`DELETE ${APPOINTMENT}`]: () => {
        appointment = null;
        return new Response(null, { status: 204 });
      },
    });
    await userEvent.click(screen.getByRole("button", { name: "약속 취소" }));
    expect(screen.getByText("📅 강남역")).toBeInTheDocument();

    confirm.mockReturnValue(true);
    await userEvent.click(screen.getByRole("button", { name: "약속 취소" }));
    expect(await screen.findByRole("button", { name: "약속 정하기" })).toBeInTheDocument();
  });
});

describe("대화", () => {
  const MESSAGES = `/api/rooms/${ROOM_ID}/messages`;
  const message = (seq: number, senderId: string, text: string) => ({
    seq,
    senderId,
    senderNickname: "친구",
    text,
    sentAt: "2026-12-30T00:00:00Z",
  });

  it("새 메시지 신호가 오면 이어 읽어 보여 준다", async () => {
    stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () => Response.json({ messages: [message(1, FRIEND, "어디야")] }),
      [`GET ${MESSAGES}?after=1`]: () =>
        Response.json({ messages: [message(2, FRIEND, "다 왔어")] }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    expect(await screen.findByText("어디야")).toBeInTheDocument();

    FakeSocket.last.push({ sharing: false, latestMessageSeq: 2, participants: [] });

    expect(await screen.findByText("다 왔어")).toBeInTheDocument();
  });

  it("다른 기기에서 차단하면 이미 보이던 대화도 가린다", async () => {
    let blocked = false;
    stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () =>
        Response.json({
          ...ROOM,
          participants: ROOM.participants.map((p) => ({
            ...p,
            blocked: blocked && p.memberId === FRIEND,
          })),
        }),
      [`GET ${MESSAGES}`]: () =>
        Response.json({
          messages: [{ ...message(1, FRIEND, blocked ? "" : "어디야"), blocked }],
        }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    expect(await screen.findByText("어디야")).toBeInTheDocument();

    blocked = true;
    FakeSocket.last.push({
      sharing: false,
      latestMessageSeq: 1,
      participants: [
        { memberId: FRIEND, sharing: false, blocked: true },
        { memberId: ME.id, sharing: false, blocked: false },
      ],
    });

    expect(await screen.findByText("차단한 사람의 메시지예요.")).toBeInTheDocument();
    expect(screen.queryByText("어디야")).toBeNull();
  });

  it("내 메시지만 지울 수 있고, 지우면 자리만 남는다", async () => {
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () =>
        Response.json({
          messages: [message(1, FRIEND, "어디야"), message(2, ME.id, "잘못 보냄")],
          deletedMessageCount: 0,
        }),
      [`DELETE ${MESSAGES}/2`]: () => new Response(null, { status: 204 }),
    });
    const confirm = vi.spyOn(window, "confirm").mockReturnValueOnce(false).mockReturnValue(true);
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    const button = await screen.findByRole("button", { name: "지우기" });

    await userEvent.click(button);
    expect(screen.getByText("잘못 보냄")).toBeInTheDocument();
    await userEvent.click(button);

    expect(await screen.findByText("지운 메시지예요.")).toBeInTheDocument();
    expect(screen.queryByText("잘못 보냄")).toBeNull();
    expect(screen.queryByRole("button", { name: "지우기" })).toBeNull();
    expect(screen.getByText("어디야")).toBeInTheDocument();
    expect(confirm).toHaveBeenCalledTimes(2);
    expect(fetchMock.mock.calls.filter(([, init]) => init?.method === "DELETE")).toHaveLength(1);
  });

  it("사진은 따로 받아 보여 주고, 지우면 사라진다", async () => {
    stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () =>
        Response.json({
          messages: [
            { ...message(1, FRIEND, "📷 사진"), photo: true },
            { ...message(2, ME.id, "📷 사진"), photo: true },
          ],
          deletedMessageCount: 0,
        }),
      [`DELETE ${MESSAGES}/2`]: () => new Response(null, { status: 204 }),
    });
    vi.spyOn(window, "confirm").mockReturnValue(true);
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });

    expect(await screen.findByRole("img", { name: "친구 사진" })).toHaveAttribute(
      "src",
      `${MESSAGES}/1/photo`,
    );
    await userEvent.click(screen.getByRole("button", { name: "지우기" }));

    expect(await screen.findByText("지운 메시지예요.")).toBeInTheDocument();
    expect(screen.queryByRole("img", { name: "내 사진" })).toBeNull();
    expect(screen.getByRole("img", { name: "친구 사진" })).toBeInTheDocument();
  });

  it("자주 쓰는 말은 한 번 눌러 보내고, 쓰던 글은 그대로 둔다", async () => {
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () => Response.json({ messages: [], deletedMessageCount: 0 }),
      [`POST ${MESSAGES}`]: () => Response.json(message(1, ME.id, "어디야?"), { status: 201 }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    const input = await screen.findByRole("textbox", { name: "메시지" });
    await userEvent.type(input, "어디야?");

    await userEvent.click(screen.getByRole("button", { name: "어디야?" }));

    const posts = fetchMock.mock.calls.filter(([, init]) => init?.method === "POST");
    expect(posts.map(([, init]) => JSON.parse(String(init?.body)))).toEqual([{ text: "어디야?" }]);
    // 쓰던 글이 마침 같은 말이어도 지우지 않는다
    expect(await screen.findByRole("button", { name: "어디야?" })).toBeEnabled();
    expect(input).toHaveValue("어디야?");
  });

  it("메시지를 골라 답장하고, 보내거나 취소하면 보통 메시지로 돌아간다", async () => {
    const original = { seq: 1, senderNickname: "친구", text: "어디야", blocked: false };
    const replied = { ...message(2, ME.id, "강남역"), replyTo: { ...original, deleted: false } };
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () => Response.json({ messages: [message(1, FRIEND, "어디야")] }),
      [`GET ${MESSAGES}?after=1`]: () => Response.json({ messages: [replied] }),
      [`POST ${MESSAGES}`]: () => Response.json(replied, { status: 201 }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    const button = await screen.findByRole("button", { name: "답장" });

    await userEvent.click(button);
    expect(screen.getByText("친구에게 답장: 어디야")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "답장 취소" }));
    expect(screen.queryByText("친구에게 답장: 어디야")).toBeNull();

    await userEvent.click(button);
    const input = screen.getByRole("textbox", { name: "메시지" });
    expect(input).toHaveFocus();
    await userEvent.type(input, "강남역{Enter}");

    expect(await screen.findByText("친구: 어디야")).toBeInTheDocument();
    expect(screen.queryByText("친구에게 답장: 어디야")).toBeNull();
    expect(bodies(fetchMock, "POST")).toEqual([{ text: "강남역", replyToSeq: 1 }]);
  });

  it("내가 보낸 메시지에만 몇 명이 읽었는지 보이고, 읽으면 바로 바뀐다", async () => {
    stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () =>
        Response.json({ messages: [message(1, FRIEND, "어디야"), message(2, ME.id, "강남역")] }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    expect(await screen.findByText("강남역")).toBeInTheDocument();
    expect(screen.queryByText("읽음")).toBeNull();

    const live = { sharing: false, latestMessageSeq: 2, participants: [] };
    FakeSocket.last.push({ ...live, reads: [{ after: 0, upTo: 2 }] });

    expect(await screen.findAllByText("읽음")).toHaveLength(1);
  });

  it("Enter 로 보내되 한글 조합 중에는 보내지 않고, 실패하면 쓴 글을 남긴다", async () => {
    let fail = true;
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () => Response.json({ messages: [] }),
      [`GET ${MESSAGES}?after=0`]: () =>
        Response.json({ messages: [message(1, ME.id, "가는 중")] }),
      [`POST ${MESSAGES}`]: () =>
        fail
          ? Response.json({ detail: "잠시 후 다시" }, { status: 503 })
          : Response.json(message(1, ME.id, "가는 중"), { status: 201 }),
    });
    const posts = () => fetchMock.mock.calls.filter(([, init]) => init?.method === "POST");
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    const input = await screen.findByLabelText("메시지");
    await userEvent.type(input, "가는 중");

    fireEvent.keyDown(input, { key: "Enter", isComposing: true });
    expect(posts()).toHaveLength(0);

    await userEvent.type(input, "{Enter}");
    expect(await screen.findByText("잠시 후 다시")).toBeInTheDocument();
    expect(input).toHaveValue("가는 중");

    fail = false;
    await userEvent.type(input, "{Enter}");
    expect(await screen.findByRole("log")).toHaveTextContent("가는 중");
    expect(input).toHaveValue("");
    expect(posts()).toHaveLength(2);
  });
});
