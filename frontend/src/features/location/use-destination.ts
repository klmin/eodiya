import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";

import { type Destination, getMySharings, saveDestination, sharingKey } from "@/lib/api/live";

/** 이 방에서 도착하면 알리려고 내가 정한 곳. 서버도 나에게만 알려 준다. */
export function useDestination(roomId: string) {
  const queryClient = useQueryClient();
  const { data } = useQuery({
    queryKey: sharingKey,
    queryFn: ({ signal }) => getMySharings(signal),
  });
  const { mutate, isPending, error } = useMutation({
    mutationFn: (destination: Destination | null) => saveDestination(roomId, destination),
    onSettled: () => queryClient.invalidateQueries({ queryKey: sharingKey }),
  });
  const destination = data?.find((s) => s.roomId === roomId)?.destination ?? null;
  return { destination, change: mutate, isPending, error };
}
