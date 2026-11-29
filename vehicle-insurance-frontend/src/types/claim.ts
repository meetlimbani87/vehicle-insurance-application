export interface DamagePoint {
  area: string;
  severity: "Low" | "Medium" | "High" | "Critical";
  description: string;
}

export interface Claim {
  id: string;
  claimNumber: string;
  policyId: string;
  policyNumber: string;
  accidentDate: string;
  location: string;
  description: string;
  status: "Filed" | "Under Review" | "Approved" | "Rejected" | "Closed";
  estimatedAmount: number | null;
  actualAmount: number | null;
  garageQuotationAmount?: number | null;
  garageQuotationNote?: string | null;
  surveyorApprovedAmount?: number | null;
  surveyorApprovedNote?: string | null;
  filedDate: string;
  vehicleMake: string;
  vehicleModel: string;
  registrationNo: string;
  damageAssessment?: {
    points: DamagePoint[];
    eligibility: "Eligible" | "Partially Eligible" | "Not Eligible";
    aiConfidence: number;
  };
  notes: string[];
  photos: string[];
  documents?: string[];
}
