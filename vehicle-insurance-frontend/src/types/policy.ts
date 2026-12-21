export interface Policy {
  id: string;
  policyNumber: string;
  vehicleMake: string;
  vehicleModel: string;
  vehicleYear: string;
  registrationNo: string;
  vehicleType: "two-wheeler" | "car" | "suv" | "commercial";
  insuranceCompany: string;
  coverageType: "comprehensive" | "third-party" | "own-damage";
  startDate: string;
  endDate: string;
  status: "Active" | "Expired" | "Renewed" | "Cancelled" | "Pending";
  premiumAmount: number;
  ownerName: string;
  notes?: string;
  documents?: string[];
  maxClaimsPerYear?: number;
  maxClaimsPerMonth?: number;
}
