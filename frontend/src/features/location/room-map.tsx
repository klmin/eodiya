import "maplibre-gl/dist/maplibre-gl.css";

import {
  LngLatBounds,
  Map as MapLibre,
  type MapMouseEvent,
  Marker,
  NavigationControl,
  setWorkerUrl,
} from "maplibre-gl";
import workerUrl from "maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url";
import { useEffect, useRef, useState } from "react";

export type MapPerson = {
  id: string;
  name: string;
  latitude: number;
  longitude: number;
  /** 나타나도 지도를 옮기지 않는다 */ quiet?: boolean;
};

// 라이브러리가 짐작하는 워커 주소는 번들하면 맞지 않아서 직접 알려 준다
setWorkerUrl(workerUrl);

// 키 없이 쓰는 OpenStreetMap 기반 지도. 지도 서버에는 보고 있는 지역만 전달된다
const STYLE_URL = "https://tiles.openfreemap.org/styles/liberty";

export default function RoomMap({
  people,
  onPick,
}: {
  people: MapPerson[];
  /** 있으면 지도에서 한 곳을 고르는 중이다 */
  onPick?: (point: { latitude: number; longitude: number }) => void;
}) {
  const container = useRef<HTMLDivElement>(null);
  const map = useRef<MapLibre | null>(null);
  const markers = useRef(new Map<string, Marker>());
  const picking = useRef(false);
  const [supported] = useState(canUseWebGl);

  useEffect(() => {
    const created = markers.current;
    if (!supported) return;
    map.current = new MapLibre({
      container: container.current!,
      style: STYLE_URL,
      center: [127.0, 37.55],
      zoom: 9,
    });
    map.current.addControl(new NavigationControl({ showCompass: false }));
    return () => {
      map.current?.remove();
      map.current = null;
      created.clear();
    };
  }, [supported]);

  useEffect(() => {
    const current = map.current;
    picking.current = !!onPick;
    if (!current || !onPick) return;
    const pick = ({ lngLat }: MapMouseEvent) => {
      // 지도를 여러 바퀴 돌리면 경도가 범위를 넘는다
      const { lat, lng } = lngLat.wrap();
      onPick({ latitude: lat, longitude: lng });
    };
    const canvas = current.getCanvas();
    canvas.style.cursor = "crosshair";
    current.on("click", pick);
    return () => {
      canvas.style.cursor = "";
      current.off("click", pick);
    };
  }, [onPick]);

  useEffect(() => {
    const current = map.current;
    if (!current) return;
    let someoneAppeared = false;
    const ids = new Set(people.map((p) => p.id));
    for (const [id, marker] of markers.current) {
      if (!ids.has(id)) {
        marker.remove();
        markers.current.delete(id);
      }
    }
    for (const { id, name, latitude, longitude, quiet } of people) {
      const marker = markers.current.get(id);
      if (marker) {
        marker.setLngLat([longitude, latitude]);
      } else {
        someoneAppeared ||= !quiet;
        const created = new Marker({ element: nameTag(name), anchor: "bottom" });
        markers.current.set(id, created.setLngLat([longitude, latitude]).addTo(current));
      }
    }
    // 새 사람이 나타났을 때만 모두가 보이게 맞춘다. 움직일 때마다 맞추면 보던 곳을 빼앗긴다
    // 고르는 중에 움직이면 엉뚱한 곳을 누르게 된다
    if (someoneAppeared && !picking.current) {
      const bounds = new LngLatBounds();
      people.forEach((p) => bounds.extend([p.longitude, p.latitude]));
      current.fitBounds(bounds, { padding: 64, maxZoom: 15, animate: false });
    }
  }, [people]);

  if (!supported) {
    return <p className="p-4 text-sm text-muted-foreground">이 기기에서는 지도를 볼 수 없어요.</p>;
  }
  return <div ref={container} role="region" aria-label="지도" className="h-80 rounded-lg border" />;
}

function canUseWebGl(): boolean {
  return document.createElement("canvas").getContext("webgl2") !== null;
}

function nameTag(name: string): HTMLElement {
  const element = document.createElement("div");
  element.className =
    "rounded-full border-2 border-background bg-primary px-3 py-1 text-xs font-medium text-primary-foreground shadow";
  element.textContent = name;
  return element;
}
