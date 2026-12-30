import { Capacitor } from "@capacitor/core";

/** Capacitor 로 만든 Android·iOS 앱 안에서 돌고 있는지. 홈 화면에 추가한 웹은 해당하지 않는다. */
export const isApp = (): boolean => Capacitor.isNativePlatform();

export const isAndroidApp = (): boolean => Capacitor.getPlatform() === "android";
