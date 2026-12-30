import { beforeEach, expect, it, vi } from "vitest";

import { appPositionSource } from "./app-position-source";

type Callback = (location?: object, error?: { code: string }) => void;
const plugin = vi.hoisted(() => ({ addWatcher: vi.fn(), removeWatcher: vi.fn() }));
vi.mock("@capacitor/core", () => ({
  registerPlugin: () => plugin,
  Capacitor: { getPlatform: () => "android" },
}));
vi.mock("@capacitor/local-notifications", () => ({
  LocalNotifications: { requestPermissions: () => Promise.resolve() },
}));

const at = (latitude: number) => ({ latitude, longitude: 127, accuracy: 10, speed: 1 });
let emit: Callback;

beforeEach(() => {
  vi.useFakeTimers();
  plugin.removeWatcher.mockReset().mockResolvedValue(undefined);
  plugin.addWatcher.mockReset().mockImplementation((_, callback: Callback) => {
    emit = callback;
    return Promise.resolve("id");
  });
  return () => vi.useRealTimers();
});

it("움직였거나 1분이 지났을 때만 알린다", async () => {
  const onPosition = vi.fn();
  appPositionSource.watch(onPosition, vi.fn());
  await vi.advanceTimersByTimeAsync(0);

  emit(at(37.5));
  emit(at(37.50001));
  expect(onPosition).toHaveBeenCalledTimes(1);
  expect(onPosition).toHaveBeenCalledWith({ latitude: 37.5, longitude: 127, accuracy: 10 });

  emit(at(37.5002));
  expect(onPosition).toHaveBeenCalledTimes(2);

  vi.advanceTimersByTime(60_000);
  emit(at(37.5002));
  expect(onPosition).toHaveBeenCalledTimes(3);
});

it("권한이 없으면 알리고, 멈춘 뒤에는 아무것도 알리지 않는다", async () => {
  const [onPosition, onError] = [vi.fn(), vi.fn()];
  const stop = appPositionSource.watch(onPosition, onError);
  await vi.advanceTimersByTimeAsync(0);
  emit(undefined, { code: "NOT_AUTHORIZED" });
  expect(onError).toHaveBeenCalledWith("denied");

  stop();
  emit(at(37.5));
  await vi.advanceTimersByTimeAsync(0);
  expect(onPosition).not.toHaveBeenCalled();
  expect(plugin.removeWatcher).toHaveBeenCalledWith({ id: "id" });
});

it("켜지는 중에 멈춰도 위치를 계속 읽지 않는다", async () => {
  let started: (id: string) => void = () => {};
  plugin.addWatcher.mockReturnValue(new Promise((resolve) => (started = resolve)));
  const stop = appPositionSource.watch(vi.fn(), vi.fn());
  await vi.advanceTimersByTimeAsync(0);

  stop();
  started("late");
  await vi.advanceTimersByTimeAsync(0);
  expect(plugin.removeWatcher).toHaveBeenCalledWith({ id: "late" });
});
