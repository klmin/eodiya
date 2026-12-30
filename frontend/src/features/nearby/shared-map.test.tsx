import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { beforeEach, expect, it, vi } from "vitest";

import { getNearby, type Nearby } from "@/lib/api/nearby";
import { renderWithQuery } from "@/test/render";

import { SharedMap } from "./shared-map";

vi.mock("@/lib/api/nearby", () => ({ getNearby: vi.fn() }));
vi.mock("@/features/location/room-map", () => ({
  default: ({ people }: { people: { name: string }[] }) => (
    <p>지도: {people.map((p) => p.name).join()}</p>
  ),
}));
const get = vi.mocked(getNearby);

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

beforeEach(() => void get.mockReset().mockResolvedValue(NEARBY));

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
