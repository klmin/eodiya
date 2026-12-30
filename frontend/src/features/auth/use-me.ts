import { useOutletContext } from "react-router";

import type { Me } from "@/lib/api/members";

/** MembersOnly 안의 화면에서만 쓴다. */
export function useMe(): Me {
  return useOutletContext<Me>();
}
