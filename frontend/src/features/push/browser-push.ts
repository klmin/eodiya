import { deleteSubscription, saveSubscription } from "@/lib/api/push";
import { isApp } from "@/lib/platform";

export type PushStatus = "on" | "off" | "denied" | "needs-install" | "unsupported";

export async function getPushStatus(): Promise<PushStatus> {
  // 앱의 웹뷰는 Web Push 를 받지 못한다
  if (isApp()) return "unsupported";
  if (!("serviceWorker" in navigator) || !("PushManager" in window)) {
    // iOS 는 홈 화면에 추가한 앱에서만 푸시를 쓸 수 있다
    return /iPhone|iPad/.test(navigator.userAgent) ? "needs-install" : "unsupported";
  }
  if (Notification.permission === "denied") return "denied";
  return (await currentSubscription()) ? "on" : "off";
}

// 구독은 브라우저에 하나뿐이라, 켠 사람이 아니면 이어서 쓰지 않는다
const OWNER_KEY = "push-member-id";

export async function enablePush(publicKey: string, memberId: string): Promise<void> {
  // 거절하면 상태가 denied 로 바뀌어 화면이 안내한다
  if ((await Notification.requestPermission()) !== "granted") return;
  await navigator.serviceWorker.register("/sw.js");
  const { pushManager } = await navigator.serviceWorker.ready;
  // 서버 키가 바뀌었으면 예전 구독이 남아 있는 동안 새로 구독할 수 없다
  await (await pushManager.getSubscription())?.unsubscribe();
  const subscription = await pushManager.subscribe({
    userVisibleOnly: true,
    applicationServerKey: publicKey,
  });
  try {
    await save(subscription);
    localStorage.setItem(OWNER_KEY, memberId);
  } catch (e) {
    // 서버가 모르는 구독이 남으면 켜진 것처럼 보인다
    await subscription.unsubscribe();
    throw e;
  }
}

export async function disablePush(): Promise<void> {
  await deleteSubscription();
  await forgetPush();
}

/** 이 브라우저의 구독만 없앤다. 서버의 구독은 로그아웃하면 세션과 함께 없어진다. */
export async function forgetPush(): Promise<void> {
  await (await currentSubscription())?.unsubscribe();
}

/**
 * 서버의 구독은 로그인 세션에 딸려 있다. 다시 로그인했으면 켜 둔 구독을 새 세션에 잇는다.
 * 다른 사람이 로그인했으면 없앤다. 앞사람의 세션이 서버에 남아 있어도 그 알림이 여기에 뜨지 않는다.
 */
export async function keepPush(memberId: string): Promise<void> {
  const subscription = await currentSubscription();
  if (!subscription) return;
  if (localStorage.getItem(OWNER_KEY) === memberId) await save(subscription);
  else await subscription.unsubscribe();
}

async function currentSubscription(): Promise<PushSubscription | null> {
  if (!("serviceWorker" in navigator) || !("PushManager" in window)) return null;
  const registration = await navigator.serviceWorker.getRegistration("/");
  return (await registration?.pushManager.getSubscription()) ?? null;
}

function save(subscription: PushSubscription): Promise<void> {
  const { endpoint, keys } = subscription.toJSON();
  return saveSubscription({ endpoint: endpoint!, p256dh: keys!.p256dh!, auth: keys!.auth! });
}
