import { act, fireEvent, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { goTo } from "@/lib/go-to";
import { TERMS_VERSION } from "@/features/terms/documents";
import { renderWithQuery } from "@/test/render";

import { App } from "./app";

const ME = {
  id: "019b0000-0000-7000-8000-000000000001",
  nickname: "민",
  agreedToTerms: true,
  suspended: false,
  operator: false,
};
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
  reminder: "MINUTES_30",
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

vi.mock("@/lib/go-to", () => ({ goTo: vi.fn() }));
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
  sessionStorage.clear();
  vi.mocked(goTo).mockClear();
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

    await vi.waitFor(() => expect(clearWatch).toHaveBeenCalled(), { timeout: 5_000 });
    expect(screen.queryByText("📡 방 1곳에 위치 공유 중")).not.toBeInTheDocument();
  });
});

describe("App 경로", () => {
  it("로그인 서버에 다녀오면 원래 열려던 초대 화면으로 돌아온다", async () => {
    let me = guest["GET /api/me"];
    stubApi({
      "GET /api/me": () => me(),
      "GET /api/me/sharings": () => Response.json({ sharings: [] }),
      "POST /api/session": () => Response.json({ url: "https://auth.example/authorize" }),
      [`GET /api/invitations/${CODE}`]: () =>
        Response.json({ roomName: "우리 가족", ownerNickname: "친구", participantCount: 1 }),
    });
    const { unmount } = renderWithQuery(<App />, { route: `/join/${CODE}` });
    await userEvent.click(await screen.findByRole("button", { name: "로그인하고 시작하기" }));
    await vi.waitFor(() => expect(goTo).toHaveBeenCalledWith("https://auth.example/authorize"));
    unmount();

    me = () => Response.json(ME);
    renderWithQuery(<App />, { route: "/login" });

    expect(await screen.findByRole("heading", { name: "우리 가족" })).toBeInTheDocument();
    expect(path()).toBe(`/join/${CODE}`);
  });

  it("로그인하지 못하고 돌아오면 알리고, 다시 눌러도 가려던 곳을 잊지 않는다", async () => {
    sessionStorage.setItem("login.next", `/join/${CODE}`);
    stubApi({
      ...guest,
      "POST /api/session": () => Response.json({ detail: "연결할 수 없습니다." }, { status: 503 }),
    });
    renderWithQuery(<App />, { route: "/login?error" });
    expect(await screen.findByRole("alert")).toHaveTextContent("로그인하지 못했어요");

    await userEvent.click(screen.getByRole("button", { name: "로그인하고 시작하기" }));

    expect(await screen.findByText("연결할 수 없습니다.")).toBeInTheDocument();
    expect(goTo).not.toHaveBeenCalled();
    expect(sessionStorage.getItem("login.next")).toBe(`/join/${CODE}`);
  });

  it("로그아웃하면 로그인 서버에서도 로그아웃하러 간다", async () => {
    stubApi({
      ...loggedIn,
      "GET /api/rooms": () => Response.json({ rooms: [] }),
      "DELETE /api/session": () => Response.json({ url: "https://auth.example/logout" }),
    });
    renderWithQuery(<App />);

    await userEvent.click(await screen.findByRole("button", { name: "로그아웃" }));

    await vi.waitFor(() => expect(goTo).toHaveBeenCalledWith("https://auth.example/logout"));
    await vi.waitFor(() => expect(path()).toBe("/login"));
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

describe("방 목록", () => {
  it("마지막 메시지를 대화와 같은 말로 가려서 보여 준다", async () => {
    const lastMessage = {
      seq: 1,
      senderNickname: "친구",
      text: "다 왔어",
      blocked: false,
      deleted: false,
    };
    const hidden = { ...lastMessage, text: "" };
    const messages = {
      "말한 방": lastMessage,
      "지운 방": { ...hidden, deleted: true },
      "차단한 방": { ...hidden, blocked: true },
      "빈 방": undefined,
    };
    const rooms = Object.entries(messages).map(([name, lastMessage]) => ({
      id: name,
      name,
      participantCount: 2,
      unreadCount: 0,
      lastActiveAt: "2026-12-30T00:00:00Z",
      muted: false,
      lastMessage,
    }));
    stubApi({ ...loggedIn, "GET /api/rooms": () => Response.json({ rooms }) });
    renderWithQuery(<App />, { route: "/" });

    expect(await screen.findByRole("link", { name: /말한 방/ })).toHaveTextContent("친구: 다 왔어");
    expect(screen.getByRole("link", { name: /지운 방/ })).toHaveTextContent("지운 메시지예요.");
    expect(screen.getByRole("link", { name: /차단한 방/ })).toHaveTextContent(
      "차단한 사람의 메시지예요.",
    );
    expect(screen.getByRole("link", { name: /빈 방/ })).not.toHaveTextContent("친구");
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

  it("알릴 때를 고르면, 그때부터 위치를 공유할지 묻는다", async () => {
    let reminder = "MINUTES_30";
    const fetchMock = await openWith(() => ({ place: "강남역", startsAt: inMinutes(100) }), {
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json({ ...ROOM, reminder }),
      [`PUT /api/rooms/${ROOM_ID}/reminder`]: () => {
        reminder = "HOURS_2";
        return new Response(null, { status: 204 });
      },
    });
    FakeSocket.last.push(LIVE);
    const choice = await screen.findByRole("combobox", { name: /나에게 알릴 때/ });
    expect(screen.queryByText(/위치를 공유할까요/)).toBeNull();

    await userEvent.selectOptions(choice, "2시간 전");
    expect(await screen.findByText(/곧 약속이에요. 위치를 공유할까요/)).toBeInTheDocument();
    expect(bodies(fetchMock, "PUT")).toEqual([{ reminder: "HOURS_2" }]);
  });

  it("캘린더에 넣을 파일을 받는다", async () => {
    await openWith(() => ({ place: "강남역", startsAt: inMinutes(600) }));
    expect(await screen.findByRole("link", { name: "캘린더에 넣기" })).toHaveAttribute(
      "href",
      `${APPOINTMENT}/calendar.ics`,
    );
  });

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

  it("되풀이하는 약속은 이번 것만 건너뛸 수 있다", async () => {
    const thisWeek = inMinutes(600);
    let startsAt = thisWeek;
    vi.stubGlobal("confirm", () => true);
    const fetchMock = await openWith(() => ({ place: "강남역", startsAt, repeat: "WEEKLY" }), {
      [`POST ${APPOINTMENT}/skip`]: () => {
        startsAt = inMinutes(600 + 7 * 1440);
        return new Response(null, { status: 204 });
      },
    });
    expect(screen.getByText(/매주/)).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: "이번만 건너뛰기" }));

    await vi.waitFor(() =>
      expect(document.querySelector("time")).toHaveAttribute("datetime", startsAt),
    );
    const post = fetchMock.mock.calls.find(([url]) => String(url).endsWith("/skip"));
    expect(JSON.parse(String(post?.[1]?.body))).toEqual({ startsAt: thisWeek });
    // 바꿀 때 되풀이도 그대로 이어진다
    await userEvent.click(screen.getByRole("button", { name: "약속 바꾸기" }));
    expect(screen.getByRole("button", { name: "매주", pressed: true })).toBeInTheDocument();
  });

  it("이번만 시각을 바꾸고, 실패하면 쓴 것을 남긴다", async () => {
    const original = new Date("2030-01-02T19:30").toISOString();
    const to = new Date("2030-01-02T21:00").toISOString();
    let startsAt = original;
    let fail = true;
    const fetchMock = await openWith(() => ({ place: "강남역", startsAt, repeat: "WEEKLY" }), {
      [`POST ${APPOINTMENT}/move`]: () => {
        if (fail) return Response.json({ detail: "그사이 약속이 바뀌었어요." }, { status: 409 });
        startsAt = to;
        return new Response(null, { status: 204 });
      },
    });
    await userEvent.click(screen.getByRole("button", { name: "이번만 시각 바꾸기" }));
    const input = screen.getByLabelText("이번 시각");
    expect(input).toHaveValue("2030-01-02T19:30");
    fireEvent.change(input, { target: { value: "2030-01-02T21:00" } });
    await userEvent.click(screen.getByRole("button", { name: "바꾸기" }));
    expect(await screen.findByText("그사이 약속이 바뀌었어요.")).toBeInTheDocument();
    expect(screen.getByLabelText("이번 시각")).toHaveValue("2030-01-02T21:00");

    fail = false;
    await userEvent.click(screen.getByRole("button", { name: "바꾸기" }));

    await vi.waitFor(() => expect(document.querySelector("time")).toHaveAttribute("datetime", to));
    const post = fetchMock.mock.calls.findLast(([url]) => String(url).endsWith("/move"));
    expect(JSON.parse(String(post?.[1]?.body))).toEqual({ startsAt: original, to });
  });

  it("되풀이할 때만 끝나는 날을 정하고, 한 번으로 바꾸면 보내지 않는다", async () => {
    let saved: object = { place: "강남역", startsAt: inMinutes(600), repeat: "WEEKLY" };
    const fetchMock = await openWith(() => saved, {
      [`PUT ${APPOINTMENT}`]: () => {
        saved = { ...saved, until: "2030-03-05" };
        return new Response(null, { status: 204 });
      },
    });
    const sent = () => {
      const put = fetchMock.mock.calls.findLast(([, init]) => init?.method === "PUT");
      return JSON.parse(String(put?.[1]?.body));
    };
    await userEvent.click(screen.getByRole("button", { name: "약속 바꾸기" }));
    fireEvent.change(screen.getByLabelText(/끝나는 날/), { target: { value: "2030-03-05" } });
    await userEvent.click(screen.getByRole("button", { name: "정하기" }));

    expect(await screen.findByText(/매주, 3월 5일까지/)).toBeInTheDocument();
    expect(sent()).toMatchObject({ repeat: "WEEKLY", until: "2030-03-05" });

    await userEvent.click(screen.getByRole("button", { name: "약속 바꾸기" }));
    expect(screen.getByLabelText(/끝나는 날/)).toHaveValue("2030-03-05");
    await userEvent.click(screen.getByRole("button", { name: "한 번만" }));
    expect(screen.queryByLabelText(/끝나는 날/)).toBeNull();
    await userEvent.click(screen.getByRole("button", { name: "정하기" }));
    await vi.waitFor(() => expect(sent()).not.toHaveProperty("until"));
  });

  // 다른 시간대에서 정했으면 여기서는 끝나는 날이 약속 날보다 앞설 수 있다
  it("끝나는 날이 이 기기의 약속 날보다 앞서도 장소를 바꿀 수 있다", async () => {
    const startsAt = new Date("2030-01-03T16:00").toISOString();
    const fetchMock = await openWith(
      () => ({ place: "강남역", startsAt, repeat: "DAILY", until: "2030-01-02" }),
      { [`PUT ${APPOINTMENT}`]: () => new Response(null, { status: 204 }) },
    );
    await userEvent.click(screen.getByRole("button", { name: "약속 바꾸기" }));
    await userEvent.type(screen.getByLabelText("만날 곳"), " 앞");
    await userEvent.click(screen.getByRole("button", { name: "정하기" }));

    await vi.waitFor(() => {
      const put = fetchMock.mock.calls.find(([, init]) => init?.method === "PUT");
      expect(JSON.parse(String(put?.[1]?.body))).toMatchObject({
        place: "강남역 앞",
        until: "2030-01-02",
      });
    });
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

describe("읽음 표시", () => {
  it("계정에서 끄고, 실패하면 까닭을 보인다", async () => {
    let enabled = true;
    let fail = true;
    const fetchMock = stubApi({
      ...loggedIn,
      "GET /api/me/blocks": () => Response.json({ members: [], nextCursor: null }),
      "GET /api/me/read-receipts": () => Response.json({ enabled }),
      "PUT /api/me/read-receipts": () => {
        if (fail) return Response.json({ detail: "잠시 뒤에 다시 해 주세요." }, { status: 429 });
        enabled = false;
        return new Response(null, { status: 204 });
      },
    });
    renderWithQuery(<App />, { route: "/account" });

    await userEvent.click(await screen.findByRole("button", { name: "읽음 표시 끄기" }));
    expect(await screen.findByText("잠시 뒤에 다시 해 주세요.")).toBeInTheDocument();
    fail = false;
    await userEvent.click(screen.getByRole("button", { name: "읽음 표시 끄기" }));

    expect(await screen.findByRole("button", { name: "읽음 표시 켜기" })).toBeInTheDocument();
    const put = fetchMock.mock.calls.findLast(([, init]) => init?.method === "PUT");
    expect(JSON.parse(String(put?.[1]?.body))).toEqual({ enabled: false });
  });
});

describe("이용 제한", () => {
  it("막힌 사람은 이유를 물을 곳과 탈퇴만 본다", async () => {
    const fetchMock = stubApi({ "GET /api/me": () => Response.json({ ...ME, suspended: true }) });
    renderWithQuery(<App />, { route: "/account" });

    expect(await screen.findByRole("heading", { name: "이용이 제한되었어요" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "help@klmin.dev" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "탈퇴하기" })).toBeInTheDocument();
    expect(fetchMock.mock.calls.every(([url]) => String(url) === "/api/me")).toBe(true);
  });
});

describe("약관", () => {
  it("모두 동의해야 시작하고, 그 전에는 방을 읽지 않는다", async () => {
    let agreedToTerms = false;
    const fetchMock = stubApi({
      ...loggedIn,
      "GET /api/me": () => Response.json({ ...ME, agreedToTerms }),
      "PUT /api/me/terms-agreement": () => {
        agreedToTerms = true;
        return new Response(null, { status: 204 });
      },
      "GET /api/rooms": () => Response.json({ rooms: [] }),
    });
    renderWithQuery(<App />);

    const start = await screen.findByRole("button", { name: "시작하기" });
    await userEvent.click(screen.getByRole("checkbox", { name: "모두 동의해요" }));
    expect(start).toBeEnabled();
    await userEvent.click(screen.getByRole("checkbox", { name: "위치정보 이용약관에 동의해요" }));
    expect(start).toBeDisabled();
    expect(fetchMock.mock.calls.every(([url]) => String(url) === "/api/me")).toBe(true);
    await userEvent.click(screen.getByRole("checkbox", { name: "위치정보 이용약관에 동의해요" }));
    await userEvent.click(start);

    expect(await screen.findByLabelText("새 방 이름")).toBeInTheDocument();
    const [, put] = fetchMock.mock.calls.find(([, init]) => init?.method === "PUT")!;
    expect(JSON.parse(String(put?.body))).toEqual({ version: TERMS_VERSION });
  });

  it("동의하지 않고도 탈퇴할 수 있다", async () => {
    vi.spyOn(window, "confirm").mockReturnValue(true);
    const fetchMock = stubApi({
      ...loggedIn,
      "GET /api/me": () => Response.json({ ...ME, agreedToTerms: false }),
      "POST /api/me/withdrawal": () => new Response(null, { status: 204 }),
    });
    renderWithQuery(<App />);

    await userEvent.click(await screen.findByText("동의하지 않고 탈퇴하기"));
    await userEvent.click(screen.getByRole("button", { name: "탈퇴하기" }));

    await vi.waitFor(() => expect(goTo).toHaveBeenLastCalledWith("/"));
    expect(fetchMock.mock.calls.map(([url]) => String(url))).toContain("/api/me/withdrawal");
  });

  it("계정 화면에서 읽는 동안에도 위치 공유가 이어진다", async () => {
    stubApi({
      ...loggedIn,
      "GET /api/me/sharings": () => Response.json({ sharings: [{ roomId: ROOM_ID }] }),
    });
    renderWithQuery(<App />, { route: "/account" });
    await screen.findByText(/방 1곳에 위치 공유 중/);

    await userEvent.click(await screen.findByRole("link", { name: "이용약관" }));

    expect(await screen.findByRole("heading", { name: "이용약관", level: 1 })).toBeInTheDocument();
    expect(screen.getByText(/방 1곳에 위치 공유 중/)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "내 계정으로" })).toHaveAttribute("href", "/account");
  });

  it("로그인하지 않아도 읽을 수 있다", async () => {
    stubApi(guest);
    renderWithQuery(<App />, { route: "/terms/location" });

    expect(
      await screen.findByRole("heading", { name: "위치정보 이용약관", level: 1 }),
    ).toBeInTheDocument();
  });
});

describe("투표", () => {
  const POLL = `/api/rooms/${ROOM_ID}/poll`;
  const POLL_ID = "0199f0a0-0000-7000-8000-00000000000a";

  it("고른 것을 모아 보내고, 마치면 결과를 약속 장소로 쓸 수 있다", async () => {
    let choices = [0];
    let closed = false;
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${POLL}`]: () =>
        Response.json({
          poll: {
            id: POLL_ID,
            question: "어디서 볼까",
            options: ["강남", "홍대"].map((text, index) => ({
              text,
              memberIds: [...(index ? [FRIEND] : []), ...(choices.includes(index) ? [ME.id] : [])],
            })),
            closed,
          },
        }),
      [`GET /api/rooms/${ROOM_ID}/appointment`]: () => Response.json({}),
      [`PUT ${POLL}/${POLL_ID}/vote`]: () => {
        choices = [0, 1];
        return new Response(null, { status: 204 });
      },
      [`DELETE ${POLL}/${POLL_ID}`]: () => {
        closed = true;
        return new Response(null, { status: 204 });
      },
    });
    vi.stubGlobal("confirm", () => true);
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });

    const second = await screen.findByRole("checkbox", { name: /홍대 1명/ });
    expect(second).not.toBeChecked();
    await userEvent.click(second);

    expect(await screen.findByRole("checkbox", { name: /홍대 2명/ })).toBeChecked();
    const [, init] = fetchMock.mock.calls.find(([, init]) => init?.method === "PUT")!;
    expect(JSON.parse(String(init?.body))).toEqual({ choices: [0, 1] });

    await vi.waitFor(() =>
      expect(screen.getByRole("button", { name: "투표 마치기" })).toBeEnabled(),
    );
    await userEvent.click(screen.getByRole("button", { name: "투표 마치기" }));
    expect(await screen.findByRole("button", { name: "새 투표 열기" })).toBeInTheDocument();

    // 가장 많이 고른 것만 권하고, 시각은 사람이 정한다
    expect(screen.queryByRole("button", { name: "강남 약속 장소로" })).toBeNull();
    await userEvent.click(screen.getByRole("button", { name: "홍대 약속 장소로" }));
    expect(screen.getByLabelText("만날 곳")).toHaveValue("홍대");
    expect(screen.getByLabelText("만날 시각")).toHaveFocus();
    await userEvent.click(screen.getByRole("button", { name: "닫기" }));
    expect(screen.queryByLabelText("만날 곳")).toBeNull();
  });

  it("열지 못하면 쓴 것을 남기고 까닭을 보인다", async () => {
    stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${POLL}`]: () => Response.json({}),
      [`POST ${POLL}`]: () =>
        Response.json({ detail: "이미 하고 있는 투표가 있어요." }, { status: 409 }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    await userEvent.click(await screen.findByRole("button", { name: "투표 열기" }));
    await userEvent.type(screen.getByLabelText("물어볼 말"), "어디서 볼까");
    await userEvent.type(screen.getByLabelText("고를 것 1"), "강남");
    await userEvent.type(screen.getByLabelText("고를 것 2"), "홍대{Enter}");

    expect(await screen.findByText("이미 하고 있는 투표가 있어요.")).toBeInTheDocument();
    expect(screen.getByLabelText("물어볼 말")).toHaveValue("어디서 볼까");
    expect(screen.getByLabelText("고를 것 2")).toHaveValue("홍대");
  });

  it("마감이 지나면 결과가 나올 때까지 고를 수 없다", async () => {
    const poll = (closesAt: string) => ({
      id: POLL_ID,
      question: "어디서 볼까",
      options: [{ text: "강남", memberIds: [] }],
      closesAt,
    });
    let closesAt = new Date(Date.now() + 3_600_000).toISOString();
    stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${POLL}`]: () => Response.json({ poll: poll(closesAt) }),
    });
    const { unmount } = renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    expect(await screen.findByRole("checkbox", { name: /강남/ })).toBeEnabled();
    expect(screen.getByText(/마감$/)).toBeInTheDocument();
    unmount();

    closesAt = new Date(Date.now() - 1000).toISOString();
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    expect(await screen.findByRole("checkbox", { name: /강남/ })).toBeDisabled();
    expect(screen.getByText(/곧 결과가 나와요/)).toBeInTheDocument();
  });

  it("빈칸은 빼고 연다", async () => {
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${POLL}`]: () => Response.json({}),
      [`POST ${POLL}`]: () => new Response(null, { status: 204 }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });

    await userEvent.click(await screen.findByRole("button", { name: "투표 열기" }));
    await userEvent.type(screen.getByLabelText("물어볼 말"), "어디서 볼까");
    await userEvent.type(screen.getByLabelText("고를 것 1"), " 강남 ");
    expect(screen.getByRole("button", { name: "열기" })).toBeDisabled();
    await userEvent.click(screen.getByRole("button", { name: "고를 것 더하기" }));
    await userEvent.type(screen.getByLabelText("고를 것 3"), "홍대");
    fireEvent.change(screen.getByLabelText(/마감 시각/), { target: { value: "2030-01-02T19:30" } });
    await userEvent.click(screen.getByRole("button", { name: "열기" }));

    expect(await screen.findByRole("button", { name: "투표 열기" })).toBeInTheDocument();
    const post = fetchMock.mock.calls.find(
      ([url, init]) => init?.method === "POST" && String(url).endsWith("/poll"),
    );
    expect(JSON.parse(String(post?.[1]?.body))).toEqual({
      question: "어디서 볼까",
      options: ["강남", "홍대"],
      closesAt: new Date("2030-01-02T19:30").toISOString(),
    });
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

  it("사진만 모아 보고, 누르면 대화의 그 자리로 간다", async () => {
    const photo = (seq: number) => ({ ...message(seq, FRIEND, "📷 사진"), photo: true });
    const pages = [
      { messages: [photo(3)], nextCursor: 3 },
      { messages: [photo(1)], nextCursor: null },
    ];
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () =>
        Response.json({
          messages: [photo(1), message(2, FRIEND, "글"), photo(3)],
          nextCursor: null,
        }),
      [`GET /api/rooms/${ROOM_ID}/photos`]: () => Response.json(pages.shift()),
      [`GET /api/rooms/${ROOM_ID}/photos?before=3`]: () => Response.json(pages.shift()),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    await userEvent.click(await screen.findByRole("button", { name: "사진 모아 보기" }));

    const album = await screen.findByRole("list", { name: "모은 사진" });
    expect(within(album).getAllByRole("img")).toHaveLength(1);
    await userEvent.click(screen.getByRole("button", { name: "더 보기" }));
    await vi.waitFor(() => expect(within(album).getAllByRole("img")).toHaveLength(2));
    expect(fetchMock.mock.calls.map(([url]) => String(url))).toContain(
      `/api/rooms/${ROOM_ID}/photos?before=3`,
    );

    await userEvent.click(within(album).getAllByRole("button")[1]!);
    expect(within(screen.getByRole("log")).getAllByRole("listitem")[0]).toHaveFocus();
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
    expect(posts.map(([, init]) => JSON.parse(String(init?.body)))).toEqual([
      { text: "어디야?", requestId: expect.any(String) },
    ]);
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
    expect(bodies(fetchMock, "POST")).toEqual([
      { text: "강남역", replyToSeq: 1, requestId: expect.any(String) },
    ]);
  });

  it("답장의 원래 메시지를 누르면 그 자리로 가고, 최근 대화로 돌아온다", async () => {
    const range = (from: number, to: number) =>
      Array.from({ length: to - from + 1 }, (_, i) =>
        message(from + i, FRIEND, `대화 ${from + i}`),
      );
    const original = { seq: 10, senderNickname: "친구", text: "대화 10", blocked: false };
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () =>
        Response.json({
          messages: [
            ...range(151, 199),
            { ...message(200, FRIEND, "그거 말이야"), replyTo: { ...original, deleted: false } },
          ],
          nextCursor: 151,
          deletedMessageCount: 0,
        }),
      [`GET ${MESSAGES}?before=31`]: () =>
        Response.json({ messages: range(1, 30), deletedMessageCount: 0 }),
      [`GET ${MESSAGES}?after=30`]: () =>
        Response.json({ messages: range(31, 80), nextCursor: 80, deletedMessageCount: 0 }),
      [`PUT ${MESSAGES}/read`]: () => new Response(null, { status: 204 }),
      [`POST ${MESSAGES}`]: () => Response.json(message(200, ME.id, "응"), { status: 201 }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    const open = async () =>
      userEvent.click(await screen.findByRole("button", { name: "친구: 대화 10" }));
    const item = (text: string) => screen.getByText(text).closest("li")!;

    await open();
    await vi.waitFor(() => expect(item("대화 10")).toHaveFocus());
    expect(screen.queryByText("그거 말이야")).toBeNull();

    await userEvent.click(screen.getByRole("button", { name: "다음 대화 보기" }));
    expect(await screen.findByText("대화 80")).toBeInTheDocument();
    expect(item("대화 30")).toHaveFocus();
    // 앞의 대화를 보고 있어도 읽은 곳은 그대로다
    expect(bodies(fetchMock, "PUT")).toEqual([{ seq: 200 }]);

    // 고른 메시지는 최근 대화로 돌아와도 잊지 않는다
    await userEvent.click(within(item("대화 10")).getByRole("button", { name: "답장" }));
    await userEvent.click(screen.getByRole("button", { name: "최근 대화로" }));
    expect(screen.getByText("그거 말이야")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "최근 대화로" })).toBeNull();
    expect(screen.getByText("친구에게 답장: 대화 10")).toBeInTheDocument();

    // 보내면 보낸 것이 보이게 최근 대화로 온다
    await open();
    await userEvent.type(screen.getByRole("textbox", { name: "메시지" }), "응{Enter}");
    expect(await screen.findByText("그거 말이야")).toBeInTheDocument();
    expect(bodies(fetchMock, "POST")).toEqual([
      { text: "응", replyToSeq: 10, requestId: expect.any(String) },
    ]);
  });

  it("메시지를 공지로 걸고 내리며, 다른 사람이 바꾸면 바로 보인다", async () => {
    let notice: object | undefined;
    const pinned = message(1, FRIEND, "강남역 2번 출구");
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () => Response.json({ messages: [pinned] }),
      [`GET /api/rooms/${ROOM_ID}/notice`]: () => Response.json({ notice }),
      [`PUT ${MESSAGES}/1/notice`]: () => {
        notice = pinned;
        return new Response(null, { status: 204 });
      },
      [`DELETE ${MESSAGES}/1/notice`]: () => {
        notice = undefined;
        return new Response(null, { status: 204 });
      },
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    const bar = () => screen.findByRole("region", { name: "공지" });

    await userEvent.click(await screen.findByRole("button", { name: "공지" }));
    expect(await bar()).toHaveTextContent("강남역 2번 출구");
    // 이미 걸린 메시지는 다시 걸 수 없다
    expect(screen.queryByRole("button", { name: "공지" })).toBeNull();
    await userEvent.click(within(await bar()).getByRole("button", { name: /강남역/ }));
    expect(within(screen.getByRole("log")).getByRole("listitem")).toHaveFocus();

    await userEvent.click(screen.getByRole("button", { name: "공지 내리기" }));
    await vi.waitFor(() => expect(screen.queryByRole("region", { name: "공지" })).toBeNull());

    notice = message(2, FRIEND, "7시로 바꿔요");
    FakeSocket.last.push({ sharing: false, latestMessageSeq: 1, participants: [] });
    expect(await bar()).toHaveTextContent("7시로 바꿔요");
    // 지우면 지운 수만 늘어난다
    notice = undefined;
    FakeSocket.last.push({
      sharing: false,
      latestMessageSeq: 1,
      deletedMessageCount: 1,
      participants: [],
    });
    await vi.waitFor(() => expect(screen.queryByRole("region", { name: "공지" })).toBeNull());
    expect(fetchMock).toHaveBeenCalledWith(`${MESSAGES}/1/notice`, expect.anything());
  });

  it("지운 메시지는 신호가 없거나 다시 읽지 못해도 공지에 남지 않는다", async () => {
    const mine = message(1, ME.id, "비밀번호 1234");
    let notice = () => Response.json({ notice: mine });
    stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () => Response.json({ messages: [mine, message(2, ME.id, "7시")] }),
      [`GET /api/rooms/${ROOM_ID}/notice`]: () => notice(),
      [`DELETE ${MESSAGES}/1`]: () => new Response(null, { status: 204 }),
    });
    vi.spyOn(window, "confirm").mockReturnValue(true);
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    const bar = () => screen.queryByRole("region", { name: "공지" });
    await screen.findByRole("region", { name: "공지" });
    await userEvent.click(screen.getAllByRole("button", { name: "지우기" })[0]!);
    await vi.waitFor(() => expect(bar()).toBeNull());

    const live = { sharing: false, latestMessageSeq: 2, participants: [] };
    notice = () => Response.json({ notice: message(2, ME.id, "7시") });
    FakeSocket.last.push({ ...live, deletedMessageCount: 1 });
    await screen.findByRole("region", { name: "공지" });
    notice = () => Response.json({}, { status: 502 });
    FakeSocket.last.push({ ...live, deletedMessageCount: 2 });
    await vi.waitFor(() => expect(bar()).toBeNull());
  });

  it("반응을 골라 바로 보고, 다시 누르면 거두고, 다른 사람의 반응도 새로 읽는다", async () => {
    const original = message(1, FRIEND, "7시에 봐요");
    const withReaction = (nicknames: string[], mine: boolean) => ({
      ...original,
      reactions: nicknames.length ? [{ reaction: "OK", nicknames, mine }] : [],
    });
    let current = withReaction([], false);
    const respond = (next: typeof current) => () => Response.json((current = next));
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () => Response.json({ messages: [current] }),
      [`GET ${MESSAGES}?before=2`]: () => Response.json({ messages: [current] }),
      [`PUT ${MESSAGES}/1/reaction`]: respond(withReaction(["민"], true)),
      [`DELETE ${MESSAGES}/1/reaction`]: respond(withReaction([], false)),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    await userEvent.click(await screen.findByRole("button", { name: "반응" }));
    await userEvent.click(screen.getByRole("button", { name: "확인" }));

    const mine = await screen.findByRole("button", { name: "확인: 민", pressed: true });
    expect(bodies(fetchMock, "PUT")).toContainEqual({ reaction: "OK" });
    expect(screen.queryByRole("button", { name: "하트" })).toBeNull();
    await userEvent.click(mine);
    await vi.waitFor(() => expect(screen.queryByRole("button", { name: /^확인/ })).toBeNull());

    current = withReaction(["친구"], false);
    FakeSocket.last.push({
      sharing: false,
      latestMessageSeq: 1,
      reactionChangeCount: 3,
      participants: [],
    });
    expect(
      await screen.findByRole("button", { name: "확인: 친구", pressed: false }),
    ).toHaveTextContent("👌 1");
  });

  it("방금 보낸 내 글은 고칠 수 있고, 오래됐거나 남의 글은 고칠 수 없다", async () => {
    const now = new Date().toISOString();
    let mine = { ...message(3, ME.id, "7시에 바요"), sentAt: now, edited: false };
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () =>
        Response.json({
          messages: [
            message(1, ME.id, "오래된 글"),
            { ...message(2, FRIEND, "친구 글"), sentAt: now },
            mine,
          ],
        }),
      [`PUT ${MESSAGES}/3`]: () => {
        mine = { ...mine, text: "7시에 봐요", edited: true };
        return Response.json(mine);
      },
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });

    // 고칠 수 있는 것은 하나뿐이다
    await userEvent.click(await screen.findByRole("button", { name: "고치기" }));
    const input = screen.getByLabelText("고칠 글");
    expect(input).toHaveValue("7시에 바요");
    expect(screen.getByRole("button", { name: "고치기" })).toBeDisabled();
    await userEvent.clear(input);
    await userEvent.type(input, "7시에 봐요");
    await userEvent.click(screen.getByRole("button", { name: "고치기" }));

    expect(await screen.findByText("7시에 봐요")).toBeInTheDocument();
    expect(screen.getByText(/ · 고침/)).toBeInTheDocument();
    expect(screen.queryByLabelText("고칠 글")).toBeNull();
    expect(bodies(fetchMock, "PUT")).toContainEqual({ text: "7시에 봐요" });
  });

  it("메시지나 사람을 이유와 함께 신고한다", async () => {
    let fail = true;
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () =>
        Response.json({ messages: [message(1, FRIEND, "나쁜 말"), message(2, ME.id, "내 글")] }),
      [`POST ${MESSAGES}/1/report`]: () =>
        fail
          ? Response.json({ detail: "지금은 신고를 받을 수 없습니다." }, { status: 503 })
          : new Response(null, { status: 204 }),
      [`POST /api/rooms/${ROOM_ID}/participants/${FRIEND}/report`]: () =>
        new Response(null, { status: 204 }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });

    // 내 메시지에는 없다
    await userEvent.click(await screen.findByRole("button", { name: "신고" }));
    const submit = () => screen.getByRole("button", { name: "신고하기" });
    expect(submit()).toBeDisabled();
    await userEvent.click(screen.getByRole("button", { name: "기타" }));
    expect(submit()).toBeDisabled();
    await userEvent.type(screen.getByLabelText("무슨 일인지"), "이상해요");
    await userEvent.click(submit());
    expect(await screen.findByText("지금은 신고를 받을 수 없습니다.")).toBeInTheDocument();
    fail = false;
    await userEvent.click(submit());
    expect(await screen.findByText(/신고를 보냈어요/)).toBeInTheDocument();
    expect(bodies(fetchMock, "POST").at(-1)).toEqual({ reason: "OTHER", detail: "이상해요" });
    await userEvent.click(screen.getByRole("button", { name: "닫기" }));

    await userEvent.click(screen.getByRole("button", { name: "친구 신고" }));
    await userEvent.click(screen.getByRole("button", { name: "스토킹·협박" }));
    await userEvent.click(submit());
    expect(await screen.findByText(/신고를 보냈어요/)).toBeInTheDocument();
    expect(bodies(fetchMock, "POST").at(-1)).toEqual({ reason: "STALKING", detail: "" });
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

  it("@ 를 쓰면 부를 사람을 골라 채운다", async () => {
    stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () => Response.json({ messages: [] }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    const input = await screen.findByLabelText("메시지");
    expect(screen.queryByRole("group", { name: "부를 사람" })).toBeNull();
    await userEvent.type(input, "@");

    const people = screen.getByRole("group", { name: "부를 사람" });
    expect(within(people).getAllByRole("button")).toHaveLength(1);
    await userEvent.click(within(people).getByRole("button", { name: "@친구" }));
    expect(input).toHaveValue("@친구 ");
    expect(input).toHaveFocus();
    expect(screen.queryByRole("group", { name: "부를 사람" })).toBeNull();
  });

  it("다시 보내면 같은 id 를, 고쳐서 보내면 새 id 를 쓴다", async () => {
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () => Response.json({ messages: [] }),
      [`POST ${MESSAGES}`]: () => Response.json({}, { status: 503 }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    const input = await screen.findByLabelText("메시지");
    const sent = () => bodies(fetchMock, "POST") as { text: string; requestId: string }[];
    for (const [count, typed] of ["가는 중{Enter}", "{Enter}", "!{Enter}"].entries()) {
      await userEvent.type(input, typed);
      await vi.waitFor(() => expect(sent()).toHaveLength(count + 1));
      await screen.findByText("요청에 실패했습니다 (503)");
    }

    const [first, again, edited] = sent();
    expect(again).toEqual(first);
    expect(edited).toMatchObject({ text: "가는 중!" });
    expect(edited!.requestId).not.toBe(first!.requestId);
  });

  it("응답을 받지 못했어도 대화에 와 있으면 보낸 것으로 본다", async () => {
    let saved = {};
    const fetchMock = stubApi({
      ...loggedIn,
      [`GET /api/rooms/${ROOM_ID}`]: () => Response.json(ROOM),
      [`GET ${MESSAGES}`]: () => Response.json({ messages: [] }),
      [`GET ${MESSAGES}?after=0`]: () => Response.json({ messages: [saved] }),
      [`POST ${MESSAGES}`]: () => Response.json({}, { status: 504 }),
    });
    renderWithQuery(<App />, { route: `/rooms/${ROOM_ID}` });
    const input = await screen.findByLabelText("메시지");
    await userEvent.type(input, "가는 중{Enter}");
    expect(await screen.findByText("요청에 실패했습니다 (504)")).toBeInTheDocument();

    const [{ requestId }] = bodies(fetchMock, "POST") as [{ requestId: string }];
    saved = { ...message(1, ME.id, "가는 중"), requestId };
    FakeSocket.last.push({ sharing: false, latestMessageSeq: 1, participants: [] });

    await vi.waitFor(() => expect(input).toHaveValue(""));
    expect(screen.queryByText("요청에 실패했습니다 (504)")).toBeNull();
    expect(screen.getByRole("log")).toHaveTextContent("가는 중");
  });
});
