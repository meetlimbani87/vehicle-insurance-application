export interface Payment {
  id: string;
  policyId: string;
  policyNumber: string;
  amount: number;
  dueDate: string;
  paidDate: string | null;
  status: "Paid" | "Pending" | "Overdue";
  receiptNo: string | null;
  interval?: "one-time" | "monthly" | "quarterly" | "half-yearly" | "annually";
}
