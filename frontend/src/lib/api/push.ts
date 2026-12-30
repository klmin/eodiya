import { request } from "./client";
import type { components } from "./schema/push";

export type PushSubscriptionInput = components["schemas"]["PushSubscriptionRequest"];

export async function getPushKey(signal?: AbortSignal): Promise<string | null> {
  type Body = components["schemas"]["PushKeyResponse"];
  return (await request<Body>("/api/push/key", { signal })).publicKey ?? null;
}

export function saveSubscription(subscription: PushSubscriptionInput): Promise<void> {
  return request<void>("/api/me/push-subscription", {
    method: "PUT",
    body: JSON.stringify(subscription),
  });
}

export function deleteSubscription(): Promise<void> {
  return request<void>("/api/me/push-subscription", { method: "DELETE" });
}
