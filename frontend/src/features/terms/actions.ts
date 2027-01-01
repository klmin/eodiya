import { type ActionState, toState } from "@/lib/action-state";
import { agreeToTerms } from "@/lib/api/members";

import { TERMS_VERSION } from "./documents";

export function submitAgreement(): Promise<ActionState> {
  return toState(agreeToTerms(TERMS_VERSION));
}
