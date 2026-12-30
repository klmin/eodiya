import "maplibre-gl/dist/maplibre-gl.css";

import {
  LngLatBounds,
  Map as MapLibre,
  Marker,
  NavigationControl,
  setWorkerUrl,
} from "maplibre-gl";
import workerUrl from "maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url";
import { useEffect, useRef, useState } from "react";

export type MapPerson = { id: string; name: string; latitude: number; longitude: number };

// 라이브러리가 짐작하는 워커 주소는 번들하면 맞지 않아서 직접 알려 준다
setWorkerUrl(workerUrl);

// 키 없이 쓰는 OpenStreetMap 기반 지도. 지도 서버에는 보고 있는 지역만 전달된다
const STYLE_URL = "https://tiles.openfreemap.org/styles/liberty";

export default function RoomMap({ people }: { people: MapPerson[] }) {
  const container = useRef<HTMLDivElement>(null);
  const map = useRef<MapLibre | null>(null);
  const markers = useRef(new Map<string, Marker>());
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
    if (!current) return;
    let someoneAppeared = false;
    const ids = new Set(people.map((p) => p.id));
    for (const [id, marker] of markers.current) {
      if (!ids.has(id)) {
        marker.remove();
        markers.current.delete(id);
      }
    }
    for (const { id, name, latitude, longitude } of people) {
      const marker = markers.current.get(id);
      if (marker) {
        marker.setLngLat([longitude, latitude]);
      } else {
        someoneAppeared = true;
        const created = new Marker({ element: nameTag(name), anchor: "bottom" });
        markers.current.set(id, created.setLngLat([longitude, latitude]).addTo(current));
      }
    }
    // 새 사람이 나타났을 때만 모두가 보이게 맞춘다. 움직일 때마다 맞추면 보던 곳을 빼앗긴다
    if (someoneAppeared) {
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
