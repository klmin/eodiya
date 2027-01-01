import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { beforeEach, expect, it, vi } from "vitest";

import { type Destination, getMySharings, saveDestination } from "@/lib/api/live";
import { sendMessage } from "@/lib/api/messages";
import { getNearby, type Nearby, searchPlaces } from "@/lib/api/nearby";
import { getAppointment } from "@/lib/api/rooms";
import { renderWithQuery } from "@/test/render";

import { SharedMap } from "./shared-map";

vi.mock("@/lib/api/messages", () => ({ sendMessage: vi.fn() }));
vi.mock("@/lib/api/nearby", () => ({ getNearby: vi.fn(), searchPlaces: vi.fn() }));
vi.mock("@/lib/api/rooms", () => ({
  getAppointment: vi.fn(),
  roomKeys: { appointment: (id: string) => ["appointment", id] },
}));
vi.mock("@/features/location/room-map", () => ({
  default: ({ people, onPick }: { people: { name: string }[]; onPick?: (p: object) => void }) => (
    <>
      <p>지도: {people.map((p) => p.name).join()}</p>
      {onPick && (
        <button onClick={() => onPick({ latitude: 37.4, longitude: 127.1 })}>지도 누르기</button>
      )}
    </>
  ),
}));
vi.mock("@/lib/api/live", () => ({
  sharingKey: ["sharings"],
  getMySharings: vi.fn(),
  saveDestination: vi.fn(),
}));
const save = vi.mocked(saveDestination);
const get = vi.mocked(getNearby);
const send = vi.mocked(sendMessage);

const me = { id: "a", name: "나", latitude: 37.498, longitude: 127.027 };
const friend = { id: "b", name: "친구", latitude: 37.5, longitude: 127.036 };
const NEARBY: Nearby = {
  latitude: 37.499,
  longitude: 127.032,
  peopleCount: 2,
  weather: { condition: "SNOW", temperature: 0.9, feelsLike: -2.2, rainChance: 60 },
  places: [
    {
      name: "국밥, 강남",
      category: "국밥",
      address: "서울 강남구",
      latitude: 37.4992,
      longitude: 127.0321,
      distance: 42,
      url: "https://place.map.kakao.com/123",
    },
  ],
};

let destination: Destination | null;
beforeEach(() => {
  destination = null;
  vi.mocked(getAppointment).mockReset().mockResolvedValue(null);
  vi.mocked(searchPlaces).mockReset();
  send.mockReset().mockResolvedValue({} as Awaited<ReturnType<typeof sendMessage>>);
  get.mockReset().mockResolvedValue(NEARBY);
  vi.mocked(getMySharings).mockImplementation(() =>
    Promise.resolve([{ roomId: "room", destination: destination ?? undefined }]),
  );
  save.mockReset().mockImplementation((_, next) => {
    destination = next;
    return Promise.resolve();
  });
});

it("누르기 전에는 찾지 않고, 누르면 중간 지점의 날씨와 장소를 보여 준다", async () => {
  renderWithQuery(<SharedMap roomId="room" myId="a" people={[me, friend]} />);
  expect(await screen.findByText("지도: 나,친구")).toBeInTheDocument();
  expect(get).not.toHaveBeenCalled();

  await userEvent.click(screen.getByRole("button", { name: "중간 지점 찾기" }));

  expect(await screen.findByRole("heading", { name: "2명의 중간 지점" })).toBeInTheDocument();
  expect(screen.getByText(/눈 1° \(체감 -2°\)/)).toHaveTextContent("60%");
  expect(screen.getByText("지도: 나,친구,🎯 중간")).toBeInTheDocument();
  const place = within(screen.getByRole("list", { name: "주변 장소" }));
  expect(place.getByRole("link", { name: "길찾기" })).toHaveAttribute(
    "href",
    `https://map.kakao.com/link/to/${encodeURIComponent("국밥, 강남")},37.4992,127.0321`,
  );

  // 종류를 바꾸는 동안에도 중간 지점은 지도에 남는다
  get.mockReturnValue(new Promise(() => {}));
  await userEvent.click(screen.getByRole("button", { name: "카페" }));
  expect(screen.getByText("지도: 나,친구,🎯 중간")).toBeInTheDocument();
  expect(screen.queryByRole("list", { name: "주변 장소" })).not.toBeInTheDocument();
  expect(get).toHaveBeenLastCalledWith("room", "CAFE", expect.anything());
});

it("누가 공유를 끄면 예전 결과를 버리고 새로 찾는다", async () => {
  function Room() {
    const [people, setPeople] = useState([me, friend]);
    return (
      <>
        <SharedMap roomId="room" myId="a" people={people} />
        <button onClick={() => setPeople([me])}>친구가 끔</button>
      </>
    );
  }
  renderWithQuery(<Room />);
  await userEvent.click(screen.getByRole("button", { name: "중간 지점 찾기" }));
  await screen.findByText("지도: 나,친구,🎯 중간");

  get.mockResolvedValue({ ...NEARBY, peopleCount: 1, weather: undefined, places: undefined });
  await userEvent.click(screen.getByRole("button", { name: "친구가 끔" }));

  expect(screen.getByText("지도: 나")).toBeInTheDocument();
  expect(await screen.findByText("지금은 장소를 찾을 수 없어요.")).toBeInTheDocument();
  expect(screen.getByText("지도: 나")).toBeInTheDocument();
});

it("내 위치가 없으면 찾을 수 없다", async () => {
  renderWithQuery(<SharedMap roomId="room" myId="a" people={[friend]} />);

  expect(await screen.findByRole("button", { name: "내 위치를 기다리는 중..." })).toBeDisabled();
});

it("지도에 없는 사람이 섞인 결과는 보여 주지 않는다", async () => {
  get.mockResolvedValue({ ...NEARBY, peopleCount: 3 });
  renderWithQuery(<SharedMap roomId="room" myId="a" people={[me, friend]} />);
  await userEvent.click(screen.getByRole("button", { name: "중간 지점 찾기" }));

  expect(await screen.findByText(/공유 중인 사람이 바뀌었어요/)).toBeInTheDocument();
  expect(screen.getByText("지도: 나,친구")).toBeInTheDocument();
});

it("지도나 장소에서 목적지를 정하고 지운다", async () => {
  renderWithQuery(<SharedMap roomId="room" myId="a" people={[me, friend]} />);
  await screen.findByText("지도: 나,친구");
  expect(screen.queryByRole("button", { name: "지도 누르기" })).not.toBeInTheDocument();

  await userEvent.click(screen.getByRole("button", { name: "목적지 정하기" }));
  await userEvent.click(screen.getByRole("button", { name: "지도 누르기" }));
  expect(save).toHaveBeenLastCalledWith("room", { latitude: 37.4, longitude: 127.1 });
  expect(await screen.findByText("지도: 나,친구,🏁 목적지")).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "지도 누르기" })).not.toBeInTheDocument();

  await userEvent.click(screen.getByRole("button", { name: "지우기" }));
  expect(await screen.findByText("지도: 나,친구")).toBeInTheDocument();

  await userEvent.click(screen.getByRole("button", { name: "중간 지점 찾기" }));
  await userEvent.click(await screen.findByRole("button", { name: "목적지로" }));
  expect(save).toHaveBeenLastCalledWith("room", { latitude: 37.4992, longitude: 127.0321 });
});

it("약속 장소를 눌러 찾고, 고른 곳을 목적지로 정한다", async () => {
  vi.mocked(getAppointment).mockResolvedValue({
    place: "강남역",
    startsAt: "2027-01-02T10:00:00Z",
    answers: [],
  });
  vi.mocked(searchPlaces).mockResolvedValueOnce([]).mockResolvedValueOnce(NEARBY.places!);
  renderWithQuery(<SharedMap roomId="room" myId="a" people={[me]} />);

  const search = await screen.findByRole("button", { name: "목적지로 찾기" });
  // 장소 이름이 밖으로 가므로 누를 때만 찾는다
  expect(searchPlaces).not.toHaveBeenCalled();
  await userEvent.click(search);
  expect(await screen.findByText(/이름이 맞는 곳을 찾지 못했어요/)).toBeInTheDocument();

  await userEvent.click(search);
  await userEvent.click(await screen.findByRole("button", { name: "국밥, 강남 목적지로" }));
  expect(searchPlaces).toHaveBeenLastCalledWith("room", "강남역");
  expect(save).toHaveBeenLastCalledWith("room", { latitude: 37.4992, longitude: 127.0321 });
  expect(await screen.findByText("지도: 나,🏁 목적지")).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "목적지로 찾기" })).toBeNull();
});

it("남은 시간은 내 화면에만 보이고, 누를 때만 도착할 시각을 방에 알린다", async () => {
  destination = { latitude: 37.52, longitude: 127.027 };
  renderWithQuery(<SharedMap roomId="room" myId="a" myAccuracy={20} people={[me, friend]} />);

  const estimate = within(await screen.findByRole("region", { name: "도착 예정" }));
  expect(estimate.getByText("2.4km")).toBeInTheDocument();
  expect(send).not.toHaveBeenCalled();

  await userEvent.click(estimate.getByRole("button", { name: "차로 10분쯤" }));
  expect(await estimate.findByText("방에 알렸어요.")).toBeInTheDocument();
  expect(send).toHaveBeenCalledTimes(1);
  // 거리는 목적지를 드러내므로 싣지 않는다
  expect(send.mock.lastCall?.[1].text).toMatch(/^🕐 .+쯤 도착할 것 같아요. \(차로\)$/);
  expect(send.mock.lastCall?.[1].text).not.toMatch(/km|분/);
});

it("걷기에 멀면 차로만 알리고, 내 위치가 부정확하면 계산하지 않는다", async () => {
  destination = { latitude: 35.1152, longitude: 129.0422 };
  const { unmount } = renderWithQuery(
    <SharedMap roomId="room" myId="a" myAccuracy={20} people={[me]} />,
  );
  expect(await screen.findByRole("button", { name: /^차로/ })).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: /^걸어서/ })).toBeNull();
  unmount();

  renderWithQuery(<SharedMap roomId="room" myId="a" myAccuracy={3_000} people={[me]} />);
  expect(await screen.findByText(/내 위치가 정확하지 않아/)).toBeInTheDocument();
  expect(screen.queryByRole("region", { name: "도착 예정" })).toBeNull();
});
