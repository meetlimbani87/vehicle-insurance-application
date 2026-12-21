export interface User {
  id: string;
  name: string;
  email: string;
  phone: string;
  role: "user" | "admin";
  status: "Active" | "Suspended";
  policiesCount: number;
  claimsCount: number;
  joinedDate: string;
}
