import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { ApiError, errorMessage, request } from "./client";

function mockFetch(status: number, body?: unknown) {
  const fetchMock = vi.fn().mockResolvedValue(
    new Response(body === undefined ? null : JSON.stringify(body), {
      status,
      headers: body === undefined ? {} : { "Content-Type": "application/json" },
    }),
  );
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=token-1";
});

afterEach(() => {
  document.cookie = "XSRF-TOKEN=; max-age=0";
  vi.unstubAllGlobals();
});

describe("request", () => {
  it("같은 오리진의 /api 경로로 호출하고 JSON을 돌려준다", async () => {
    const fetchMock = mockFetch(200, [{ id: 1 }]);

    await expect(request("/api/rooms")).resolves.toEqual([{ id: 1 }]);
    expect(fetchMock.mock.calls[0][0]).toBe("/api/rooms");
  });

  it("/api 로 시작하지 않는 경로는 호출하지 않는다", async () => {
    const fetchMock = mockFetch(200, {});

    await expect(request("https://example.com/api/rooms")).rejects.toThrow(/\/api\//);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("본문이 없는 응답(204)은 undefined를 돌려준다", async () => {
    mockFetch(204);

    await expect(request("/api/rooms/1", { method: "DELETE" })).resolves.toBeUndefined();
  });

  it("본문이 있으면 Content-Type 기본값을 붙이고, Headers 객체로 넘긴 헤더도 보낸다", async () => {
    const fetchMock = mockFetch(200, {});

    await request("/api/rooms", {
      method: "POST",
      body: "{}",
      headers: new Headers({ "X-Request-Id": "abc" }),
    });

    const headers = (fetchMock.mock.calls[0][1] as RequestInit).headers as Headers;
    expect(headers.get("X-Request-Id")).toBe("abc");
    expect(headers.get("Content-Type")).toBe("application/json");
  });

  it("변경 요청에는 XSRF-TOKEN 쿠키 값을 헤더로 보내고, 조회에는 보내지 않는다", async () => {
    const fetchMock = mockFetch(204);

    await request("/api/rooms/1", { method: "DELETE" });
    await request("/api/rooms");

    const sent = fetchMock.mock.calls.map((c) => (c[1].headers as Headers).get("X-XSRF-TOKEN"));
    expect(sent).toEqual(["token-1", null]);
  });

  it("쿠키가 없으면 먼저 조회해서 받은 뒤 보낸다", async () => {
    document.cookie = "XSRF-TOKEN=; max-age=0";
    const fetchMock = vi.fn().mockImplementation(async (url: string) => {
      if (url === "/api/me") document.cookie = "XSRF-TOKEN=token-2";
      return new Response(null, { status: url === "/api/me" ? 401 : 204 });
    });
    vi.stubGlobal("fetch", fetchMock);

    await request("/api/session", { method: "DELETE" });

    expect(fetchMock.mock.calls.map((c) => c[0])).toEqual(["/api/me", "/api/session"]);
    expect((fetchMock.mock.calls[1][1].headers as Headers).get("X-XSRF-TOKEN")).toBe("token-2");
  });

  it("호출하는 쪽 signal로 취소할 수 있다", async () => {
    const fetchMock = mockFetch(200, {});
    const controller = new AbortController();

    await request("/api/rooms", { signal: controller.signal });
    controller.abort();

    expect(((fetchMock.mock.calls[0][1] as RequestInit).signal as AbortSignal).aborted).toBe(true);
  });

  it("Problem Details를 ApiError로 바꾸고 필드 오류를 메시지에 붙인다", async () => {
    mockFetch(400, {
      status: 400,
      detail: "입력값을 확인해 주세요.",
      errors: [{ field: "name", message: "must not be blank" }],
    });

    const error = await request("/api/rooms").catch((e: unknown) => e);

    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).status).toBe(400);
    expect((error as ApiError).message).toBe("입력값을 확인해 주세요. (name: must not be blank)");
  });
});

describe("errorMessage", () => {
  it("ApiError는 백엔드 메시지를, 그 외에는 공통 메시지를 돌려준다", () => {
    expect(errorMessage(new ApiError(409, "이미 있습니다"))).toBe("이미 있습니다");
    expect(errorMessage(new TypeError("Failed to fetch"))).toBe("백엔드에 연결할 수 없습니다.");
  });
});
