import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api";
import { QUERY_KEYS } from "@/constants/queryKeys";
import { toast } from "sonner";

export type CheckStatus = "Verified" | "Passed" | "Warning" | "Failed" | "Requires Manual Review" | "Pending";

export interface AssessmentCheck {
  id: string;
  title: string;
  status: CheckStatus;
  extractedValue?: string | null;
  policyValue?: string | null;
  message: string;
  weight: number;
}

export interface AssessmentCategory {
  id: "description" | "photos" | "policy" | "payment";
  label: string;
  weightPercent: number;
  score: number;
  contribution: number;
  status: CheckStatus;
  method: string;
  reason: string;
  checks: AssessmentCheck[];
}

export interface AssessmentDamageItem {
  component: string;
  location?: string | null;
  damageType?: string | null;
  severity?: string | null;
  confidence?: number | null;
  description?: string | null;
  verification: "AI_DETECTED" | "HUMAN_VERIFIED" | "UNCLEAR";
}

export interface CalcLine {
  label: string;
  amount?: number | null;
  note?: string | null;
}

export interface CostCalculation {
  basis: "AI_ESTIMATE" | "GARAGE_QUOTATION" | "SURVEYOR_APPROVED";
  label: string;
  grossAmount: number;
  excludedAmount: number;
  depreciationAmount: number;
  compulsoryDeductible?: number | null;
  voluntaryDeductible?: number | null;
  totalDeductible?: number | null;
  deductibleComplete: boolean;
  idvCap?: number | null;
  payable: number;
  preliminary: boolean;
  lines: CalcLine[];
  notes: string[];
}

export interface AssessmentCostComponent {
  component: string;
  materialType?: string | null;
  estimatedCost?: number | null;
  low?: number | null;
  high?: number | null;
  basis?: string | null;
  covered?: boolean | null;
  exclusionReason?: string | null;
}

export interface ClaimAssessmentData {
  claimId: string;
  mode: "api" | "local";
  assessedAt: string;
  eligibilityMatchScore: number;
  uncappedMatchScore?: number | null;
  eligibility: "Eligible" | "Needs Review" | "Ineligible";
  overallStatus: CheckStatus;
  requiresManualReview: boolean;
  summary: string;
  disclaimer: string;
  criticalFailures: string[];
  manualReviewReasons: string[];
  categories: AssessmentCategory[];
  damageItems: AssessmentDamageItem[];
  photos: {
    photoCount: number;
    analysed: boolean;
    containsVehicle?: boolean | null;
    imageClear?: boolean | null;
    detectedMake?: string | null;
    detectedModel?: string | null;
    detectedRegistration?: string | null;
    note?: string | null;
  };
  description: {
    valid: boolean;
    status: CheckStatus;
    issues: string[];
    extractedDate?: string | null;
    extractedDateText?: string | null;
    dateAmbiguous: boolean;
    extractedTime?: string | null;
    extractedLocation?: string | null;
    extractedRegistration?: string | null;
  };
  policy: {
    policyNumber: string;
    startDate?: string | null;
    endDate?: string | null;
    status?: string | null;
    coverageType?: string | null;
    idv?: number | null;
    compulsoryDeductible?: number | null;
    voluntaryDeductible?: number | null;
    zeroDepreciation?: boolean | null;
    addOns: string[];
    validityStatus: CheckStatus;
    validityMessage: string;
  };
  costs: {
    aiEstimate?: number | null;
    aiEstimateSource?: string | null;
    uncertainty?: string | null;
    garageQuotation?: number | null;
    garageQuotationNote?: string | null;
    surveyorApproved?: number | null;
    surveyorApprovedNote?: string | null;
    differences: string[];
  };
  costComponents: AssessmentCostComponent[];
  calculations: CostCalculation[];
  missingDocuments: string[];
  nextActions: string[];
  surveyorQuestions: {
    question: string;
    intent?: string | null;
    recommendedAnswer?: string | null;
    documentsToKeepReady: string[];
  }[];
}

const assessmentKey = (id?: string) => ["claimAssessment", id];

export function useClaimAssessment(id: string | undefined) {
  return useQuery({
    queryKey: assessmentKey(id),
    queryFn: async () => {
      try {
        return (await apiFetch(`/claims/${id}/assessment`)) as ClaimAssessmentData;
      } catch (err: any) {
        if (err?.message?.includes("not been assessed")) return null;
        throw err;
      }
    },
    enabled: !!id,
    retry: false,
  });
}

function useInvalidateClaim() {
  const qc = useQueryClient();
  return (id: string) => {
    qc.invalidateQueries({ queryKey: assessmentKey(id) });
    qc.invalidateQueries({ queryKey: [QUERY_KEYS.CLAIM, id] });
    qc.invalidateQueries({ queryKey: [QUERY_KEYS.CLAIMS] });
  };
}

export function useSaveGarageQuotation() {
  const invalidate = useInvalidateClaim();
  return useMutation({
    mutationFn: ({ id, amount, note }: { id: string; amount: number; note?: string }) =>
      apiFetch(`/claims/${id}/garage-quotation`, { method: "PATCH", body: JSON.stringify({ amount, note }) }),
    onSuccess: (_d, { id }) => {
      invalidate(id);
      toast.success("Garage quotation saved. The AI estimate was not changed.");
    },
    onError: (err: Error) => toast.error(err.message),
  });
}

export function useSaveSurveyorApproved() {
  const invalidate = useInvalidateClaim();
  return useMutation({
    mutationFn: ({ id, amount, note }: { id: string; amount: number; note?: string }) =>
      apiFetch(`/claims/${id}/surveyor-approved-amount`, { method: "PATCH", body: JSON.stringify({ amount, note }) }),
    onSuccess: (_d, { id }) => {
      invalidate(id);
      toast.success("Surveyor-approved cost saved.");
    },
    onError: (err: Error) => toast.error(err.message),
  });
}

export function useVerifyDamageItem() {
  const invalidate = useInvalidateClaim();
  return useMutation({
    mutationFn: ({ id, index, status }: { id: string; index: number; status: "HUMAN_VERIFIED" | "UNCLEAR" | "AI_DETECTED" }) =>
      apiFetch(`/claims/${id}/assessment/damage-items/${index}/verification`, { method: "PATCH", body: JSON.stringify({ status }) }),
    onSuccess: (_d, { id }) => invalidate(id),
    onError: (err: Error) => toast.error(err.message),
  });
}

export interface DescriptionCheck {
  valid: boolean;
  status: string;
  issues: string[];
  extractedDate?: string | null;
  dateAmbiguous: boolean;
  dateMatchesForm?: boolean;
}

export function validateDescription(description: string, accidentDate?: string): Promise<DescriptionCheck> {
  return apiFetch("/claims/validate-description", {
    method: "POST",
    body: JSON.stringify({ description, accidentDate }),
  }) as Promise<DescriptionCheck>;
}
