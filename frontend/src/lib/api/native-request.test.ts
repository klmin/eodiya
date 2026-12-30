import { CapacitorHttp } from "@capacitor/core";
import { afterEach, expect, it, vi } from "vitest";

import { nativePut } from "./native-request";

vi.mock("@capacitor/core", () => ({ CapacitorHttp: { put: vi.fn() } }));
const put = vi.mocked(CapacitorHttp.put);
const response = (status: number) => ({ status, data: "", headers: {}, url: "" });

afterEach(() => void (document.cookie = "XSRF-TOKEN=; max-age=0"));

it("같은 서버로 CSRF 토큰과 함께 보내고, 실패는 상태 코드로 알린다", async () => {
  document.cookie = "XSRF-TOKEN=token-1";
  put.mockResolvedValueOnce(response(204)).mockResolvedValueOnce(response(409));

  await nativePut("/api/me/location", { latitude: 1 });
  expect(put.mock.calls[0][0]).toMatchObject({
    url: `${window.location.origin}/api/me/location`,
    headers: { "X-XSRF-TOKEN": "token-1" },
    data: { latitude: 1 },
  });

  await expect(nativePut("/api/me/location", {})).rejects.toMatchObject({ status: 409 });
});
