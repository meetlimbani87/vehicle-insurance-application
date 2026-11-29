import type { ClaimAssessmentData } from "@/hooks/useClaimAssessment";

export function makeAssessment(overrides: Partial<ClaimAssessmentData> = {}): ClaimAssessmentData {
  return {
    claimId: "c1",
    mode: "api",
    assessedAt: "2026-12-06T10:00:00Z",
    eligibilityMatchScore: 88,
    eligibility: "Eligible",
    overallStatus: "Passed",
    requiresManualReview: false,
    summary: "Evidence matches the policy requirements (match score 88). A surveyor still decides the outcome.",
    disclaimer: "The AI Eligibility Match Score shows how closely the submitted evidence matches the policy requirements. It is not the probability that the claim will be approved.",
    criticalFailures: [],
    manualReviewReasons: [],
    categories: [
      {
        id: "description", label: "Incident Description", weightPercent: 40, score: 100, contribution: 40, status: "Passed",
        method: "Each check is weighted.", reason: "All checks in this category passed.",
        checks: [
          { id: "desc_readable", title: "Readable text", status: "Passed", message: "The description reads as normal sentences.", weight: 25 },
          { id: "desc_date", title: "Accident date", status: "Verified", extractedValue: "05/12/2026", policyValue: "05/12/2026", message: "The description date matches the date entered on the claim.", weight: 15 },
        ],
      },
      {
        id: "photos", label: "Damage Photo Scan", weightPercent: 30, score: 100, contribution: 30, status: "Passed",
        method: "Photos are scored.", reason: "All checks in this category passed.",
        checks: [{ id: "img_vehicle", title: "Image shows a vehicle", status: "Passed", message: "A motor vehicle is visible.", weight: 30 }],
      },
      {
        id: "policy", label: "Policy & Claims Cap", weightPercent: 20, score: 90, contribution: 18, status: "Warning",
        method: "Policy checks.", reason: "Registration: mismatch.",
        checks: [
          { id: "pol_period", title: "Accident within policy period", status: "Passed", extractedValue: "05/12/2026", policyValue: "01/12/2026 to 01/12/2027", message: "The accident date 05/12/2026 is within the policy period.", weight: 25 },
          { id: "veh_reg_description", title: "Registration in description", status: "Warning", extractedValue: "GJ05AB9999", policyValue: "GJ05AB1234", message: "The registration number does not match the policy vehicle. Verify the vehicle before proceeding.", weight: 5 },
        ],
      },
      {
        id: "payment", label: "Premium Payment Logs", weightPercent: 10, score: 100, contribution: 10, status: "Passed",
        method: "Judged against the accident date.", reason: "All checks in this category passed.",
        checks: [{ id: "pay_due", title: "Instalments due before the accident were paid", status: "Passed", message: "Every instalment due on or before the accident date had been paid.", weight: 60 }],
      },
    ],
    damageItems: [
      { component: "Front bumper", location: "front", damageType: "crack", severity: "High", confidence: 92, description: "cracked and partly detached", verification: "AI_DETECTED" },
      { component: "Right headlight", location: "front-right", damageType: "broken", severity: "Medium", confidence: 40, description: "damaged", verification: "UNCLEAR" },
      { component: "Right fender", location: "front-right", damageType: "dent", severity: "Medium", confidence: 88, description: "dented", verification: "HUMAN_VERIFIED" },
    ],
    photos: { photoCount: 2, analysed: true, containsVehicle: true, imageClear: true, note: "Visible front-right damage." },
    description: { valid: true, status: "Passed", issues: [], extractedDate: "2026-12-05", dateAmbiguous: true, extractedTime: "10:30 AM", extractedLocation: "Science City Road, Ahmedabad", extractedRegistration: "GJ05AB1234" },
    policy: {
      policyNumber: "SSG/MOT/2026/0048213", startDate: "2026-12-01", endDate: "2027-12-01", status: "ACTIVE", coverageType: "comprehensive",
      idv: 680000, compulsoryDeductible: 2000, voluntaryDeductible: 1000, zeroDepreciation: true, addOns: ["Zero Depreciation"],
      validityStatus: "Passed", validityMessage: "The accident date 05/12/2026 is within the policy period 01/12/2026 to 01/12/2027.",
    },
    costs: {
      aiEstimate: 37500, aiEstimateSource: "AI (test-model)", uncertainty: "AI estimates are indicative ranges, not workshop quotations.",
      garageQuotation: 31000, garageQuotationNote: "ABC Motors", surveyorApproved: null, surveyorApprovedNote: null,
      differences: ["AI estimate ₹37,500 is ₹6,500 higher than the garage quotation ₹31,000 (17% higher)."],
    },
    costComponents: [
      { component: "Front bumper replacement", materialType: "plastic", estimatedCost: 12000, low: 10000, high: 14000, basis: "Typical market price", covered: true },
      { component: "Old scratch", materialType: "metal", estimatedCost: 2000, basis: "Pre-existing", covered: false, exclusionReason: "Pre-existing damage" },
    ],
    calculations: [
      {
        basis: "AI_ESTIMATE", label: "AI estimate", grossAmount: 37500, excludedAmount: 0, depreciationAmount: 0,
        compulsoryDeductible: 2000, voluntaryDeductible: 1000, totalDeductible: 3000, deductibleComplete: true, idvCap: 680000, payable: 34500, preliminary: true,
        lines: [{ label: "Front bumper replacement", amount: 12000, note: "Typical" }, { label: "Compulsory deductible", amount: -2000 }],
        notes: ["Zero-depreciation add-on is included, so no depreciation is deducted from parts."],
      },
      {
        basis: "GARAGE_QUOTATION", label: "Garage quotation", grossAmount: 31000, excludedAmount: 0, depreciationAmount: 0,
        totalDeductible: 3000, deductibleComplete: true, payable: 28000, preliminary: true, lines: [{ label: "Garage quotation", amount: 31000 }], notes: [],
      },
    ],
    missingDocuments: ["Supporting documents (for example FIR, driving licence, RC)"],
    nextActions: ["Evidence matches the policy. Proceed to surveyor inspection; this is not an approval."],
    surveyorQuestions: [{ question: "What was the speed at impact?", intent: "To check the damage fits the account.", recommendedAnswer: "State the real speed.", documentsToKeepReady: ["Driving licence"] }],
    ...overrides,
  };
}
