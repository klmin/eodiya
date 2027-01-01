import { type ActionState, toState } from "@/lib/action-state";
import { type Appointment, moveAppointment, type Reminder, setReminder } from "@/lib/api/rooms";

/** time 은 이 기기 시간대의 값(datetime-local). */
export function submitMove(roomId: string, seen: Appointment, time: string): Promise<ActionState> {
  return toState(moveAppointment(roomId, seen, new Date(time)));
}

export function submitReminder(roomId: string, reminder: Reminder): Promise<ActionState> {
  return toState(setReminder(roomId, reminder));
}
