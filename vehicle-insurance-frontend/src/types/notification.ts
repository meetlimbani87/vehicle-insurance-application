export interface Notification {
  id: string;
  type: "payment" | "claim" | "policy" | "system";
  title: string;
  message: string;
  timestamp: string;
  read: boolean;
  icon: string;
}
