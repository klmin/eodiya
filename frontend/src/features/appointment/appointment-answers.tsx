import { useMutation, useQueryClient } from "@tanstack/react-query";

import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { answerAppointment, type Appointment, type Room, roomKeys } from "@/lib/api/rooms";

type Props = { room: Room; myId: string; appointment: Appointment };

const CHOICES = [
  { going: true, label: "갈게요" },
  { going: false, label: "못 가요" },
];

/** 누가 오는지 보여 주고, 내 답을 받는다. */
export function AppointmentAnswers({ room, myId, appointment }: Props) {
  const queryClient = useQueryClient();
  const { mutate, isPending, error } = useMutation({
    mutationFn: (going: boolean) => answerAppointment(room.id, appointment, going),
    onSettled: () => queryClient.invalidateQueries({ queryKey: roomKeys.appointment(room.id) }),
  });
  const answers = new Map(appointment.answers.map((a) => [a.memberId, a.going]));
  const names = (going: boolean | undefined) =>
    room.participants
      .filter((p) => answers.get(p.memberId) === going)
      .map((p) => p.nickname)
      .join(", ");
  const groups = [
    { label: "가요", names: names(true) },
    { label: "못 가요", names: names(false) },
    { label: "아직", names: names(undefined) },
  ].filter((group) => group.names);

  return (
    <div className="flex flex-col gap-2">
      <ul aria-label="약속에 오는 사람" className="text-muted-foreground">
        {groups.map((group) => (
          <li key={group.label} className="wrap-anywhere">
            {group.label}: {group.names}
          </li>
        ))}
      </ul>
      <div className="flex gap-2">
        {CHOICES.map(({ going, label }) => {
          const chosen = answers.get(myId) === going;
          return (
            <Button
              key={label}
              size="sm"
              variant={chosen ? "default" : "outline"}
              aria-pressed={chosen}
              disabled={isPending}
              onClick={() => !chosen && mutate(going)}
            >
              {label}
            </Button>
          );
        })}
      </div>
      {error && (
        <p role="alert" className="text-destructive">
          {errorMessage(error)}
        </p>
      )}
    </div>
  );
}
