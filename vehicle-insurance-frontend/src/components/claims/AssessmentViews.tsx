import { useState } from "react";
import {
  AlertTriangle, CheckCircle2, ChevronDown, ChevronRight, Brain, ClipboardList, MessageSquare, ShieldAlert, FileWarning,
  Camera, Loader2, XCircle, Clock, Eye, BadgeCheck,
} from "lucide-react";
import { Card } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
  type ClaimAssessmentData, type CheckStatus, type AssessmentCheck, type CostCalculation,
  useSaveGarageQuotation, useSaveSurveyorApproved, useVerifyDamageItem,
} from "@/hooks/useClaimAssessment";

const rupee = (n?: number | null) => (n == null ? "Not available" : `₹${n.toLocaleString("en-IN")}`);

const fmtDate = (iso?: string | null) => {
  if (!iso) return "Not available";
  const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(iso);
  return m ? `${m[3]}/${m[2]}/${m[1]}` : iso;
};

type BadgeVariant = "success" | "warning" | "destructive" | "outline" | "secondary";
const statusVariant = (s: CheckStatus): BadgeVariant =>
  s === "Verified" || s === "Passed" ? "success" : s === "Failed" ? "destructive" : s === "Pending" ? "outline" : "warning";

function StatusIcon({ status }: { status: CheckStatus }) {
  if (status === "Verified" || status === "Passed") return <CheckCircle2 className="h-4 w-4 text-emerald-600 shrink-0 mt-0.5" />;
  if (status === "Failed") return <XCircle className="h-4 w-4 text-destructive shrink-0 mt-0.5" />;
  if (status === "Pending") return <Clock className="h-4 w-4 text-muted-foreground shrink-0 mt-0.5" />;
  return <AlertTriangle className="h-4 w-4 text-brand-warn shrink-0 mt-0.5" />;
}

function CheckRow({ check }: { check: AssessmentCheck }) {
  const [open, setOpen] = useState(check.status === "Failed" || check.status === "Warning" || check.status === "Requires Manual Review");
  const problem = check.status !== "Passed" && check.status !== "Verified";
  return (
    <div className={`rounded-xl border text-xs ${check.status === "Failed" ? "border-destructive/40 bg-destructive/5" : "bg-background"}`}>
      <button type="button" onClick={() => setOpen(!open)} className="w-full flex items-start justify-between gap-3 p-3 text-left">
        <div className="flex items-start gap-2.5">
          <StatusIcon status={check.status} />
          <div>
            <p className="font-bold text-foreground">{check.title}</p>
            {!open && <p className="text-[11px] text-muted-foreground mt-0.5 line-clamp-1">{check.message}</p>}
          </div>
        </div>
        <div className="flex items-center gap-2 shrink-0">
          <Badge variant={statusVariant(check.status)} className="text-[10px]">{check.status}</Badge>
          {open ? <ChevronDown className="h-3.5 w-3.5 text-muted-foreground" /> : <ChevronRight className="h-3.5 w-3.5 text-muted-foreground" />}
        </div>
      </button>
      {open && (
        <div className="px-3 pb-3 pl-9 space-y-2">
          <p className="text-[11px] text-foreground leading-relaxed">{check.message}</p>
          {(check.extractedValue || check.policyValue) && (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
              <div className={`p-2 rounded-lg border ${problem && check.policyValue ? "border-brand-warn/50 bg-brand-warn/5" : "bg-muted/20"}`}>
                <p className="text-[10px] text-muted-foreground font-medium">Found</p>
                <p className="font-semibold text-foreground break-words">{check.extractedValue || "Not found"}</p>
              </div>
              <div className="p-2 rounded-lg border bg-muted/20">
                <p className="text-[10px] text-muted-foreground font-medium">Policy / expected</p>
                <p className="font-semibold text-foreground break-words">{check.policyValue || "Not available"}</p>
              </div>
            </div>
          )}
          <p className="text-[10px] text-muted-foreground">Weight inside this category: {check.weight}</p>
        </div>
      )}
    </div>
  );
}

function CategoryCard({ cat }: { cat: ClaimAssessmentData["categories"][number] }) {
  const [open, setOpen] = useState(cat.status === "Failed" || cat.status === "Requires Manual Review");
  return (
    <div className={`border rounded-xl bg-background ${cat.status === "Failed" ? "border-destructive/40 bg-destructive/5" : ""}`}>
      <button type="button" onClick={() => setOpen(!open)} className="w-full p-3.5 text-left space-y-1">
        <div className="flex items-center justify-between gap-2">
          <span className="font-bold text-foreground text-xs">{cat.label} ({cat.weightPercent}% weight)</span>
          <div className="flex items-center gap-2">
            <Badge variant={statusVariant(cat.status)} className="text-[10px]">{cat.status}</Badge>
            {open ? <ChevronDown className="h-3.5 w-3.5 text-muted-foreground" /> : <ChevronRight className="h-3.5 w-3.5 text-muted-foreground" />}
          </div>
        </div>
        <div className="flex items-center gap-2">
          <div className="h-1.5 flex-1 rounded-full bg-muted overflow-hidden">
            <div className="h-full bg-brand-secondary" style={{ width: `${cat.score}%` }} />
          </div>
          <span className="text-[11px] font-semibold text-foreground">{cat.score}/100 &middot; adds {cat.contribution.toFixed(1)} pts</span>
        </div>
        <p className="text-[11px] text-muted-foreground leading-snug">{cat.reason}</p>
      </button>
      {open && (
        <div className="px-3.5 pb-3.5 space-y-2 border-t pt-3">
          <p className="text-[10px] text-muted-foreground italic">How this is scored: {cat.method}</p>
          {cat.checks.map((c) => <CheckRow key={c.id} check={c} />)}
        </div>
      )}
    </div>
  );
}

export function AssessmentApprovalView({ a, claimId, isAdmin, accidentDate }: { a: ClaimAssessmentData; claimId: string; isAdmin: boolean; accidentDate?: string }) {
  const verify = useVerifyDamageItem();
  const eligibilityVariant: BadgeVariant = a.eligibility === "Eligible" ? "success" : a.eligibility === "Ineligible" ? "destructive" : "warning";

  return (
    <div className="space-y-6">
      <Card className="border bg-card p-6 rounded-2xl shadow-xs space-y-6">
        <div className="flex items-start justify-between gap-3 border-b pb-4">
          <div>
            <h2 className="text-base font-bold text-foreground">AI Damage Inspection & Eligibility Analysis</h2>
            <p className="text-xs text-muted-foreground mt-0.5">How the claim evidence matches the policy requirements, check by check</p>
          </div>
          <div className="flex flex-col items-end gap-1.5">
            <Badge variant={eligibilityVariant} className="text-xs px-3 py-1">{a.eligibility}</Badge>
            {a.requiresManualReview && <Badge variant="warning" className="text-[10px]">Manual review required</Badge>}
          </div>
        </div>

        {a.mode === "local" && (
          <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 p-3 text-xs text-amber-800 dark:text-amber-300">
            <p className="font-semibold">Local analysis was used (about 80% accurate).</p>
            <p>Photographs were not analysed and costs are rough estimates. Verify everything before relying on it.</p>
          </div>
        )}

        <div className="space-y-2">
          <div className="flex justify-between text-xs font-semibold">
            <span>AI Eligibility Match Score</span>
            <span className="text-brand-accent">{a.eligibilityMatchScore} / 100</span>
          </div>
          <div className="h-3.5 w-full rounded-full bg-muted overflow-hidden p-0.5 border">
            <div className="h-full rounded-full bg-gradient-to-r from-brand-primary via-brand-secondary to-brand-accent transition-all duration-700" style={{ width: `${a.eligibilityMatchScore}%` }} />
          </div>
          {a.uncappedMatchScore != null && (
            <p className="text-[11px] text-amber-700 dark:text-amber-400">
              The evidence on its own matched {a.uncappedMatchScore} / 100, but the score is limited to {a.eligibilityMatchScore} because of the blocking failure below.
            </p>
          )}
          <p className="text-[11px] text-muted-foreground">{a.disclaimer}</p>
        </div>

        <div className="p-3 rounded-xl border bg-muted/20 text-xs">
          <span className="font-semibold text-foreground">Result: </span>
          <span className="text-foreground">{a.summary}</span>
        </div>

        {a.criticalFailures.length > 0 && (
          <div className="rounded-xl border border-destructive/40 bg-destructive/5 p-3 text-xs space-y-1">
            <p className="font-bold text-destructive flex items-center gap-1.5"><ShieldAlert className="h-4 w-4" /> Blocking failures</p>
            {a.criticalFailures.map((f, i) => <p key={i} className="text-foreground">{f}</p>)}
          </div>
        )}

        <div className={`rounded-xl border p-3.5 text-xs space-y-2 ${a.policy.validityStatus === "Failed" ? "border-destructive/40 bg-destructive/5" : "bg-background"}`}>
          <div className="flex items-center justify-between">
            <span className="font-bold text-foreground">Policy validity</span>
            <Badge variant={statusVariant(a.policy.validityStatus)} className="text-[10px]">{a.policy.validityStatus}</Badge>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
            <div><p className="text-[10px] text-muted-foreground">Policy number</p><p className="font-semibold break-all">{a.policy.policyNumber}</p></div>
            <div><p className="text-[10px] text-muted-foreground">Cover starts</p><p className="font-semibold">{fmtDate(a.policy.startDate)}</p></div>
            <div><p className="text-[10px] text-muted-foreground">Cover ends</p><p className="font-semibold">{fmtDate(a.policy.endDate)}</p></div>
            <div><p className="text-[10px] text-muted-foreground">Accident date (claim)</p><p className="font-semibold">{fmtDate(accidentDate)}</p></div>
          </div>
          <p className="text-[11px] text-foreground">{a.policy.validityMessage}</p>
        </div>

        <div className="space-y-3">
          <h3 className="text-xs font-bold text-foreground uppercase tracking-wider flex items-center gap-1.5">
            <Brain className="h-4 w-4 text-brand-primary" /> Assessment categories (40 / 30 / 20 / 10)
          </h3>
          <div className="space-y-3">
            {a.categories.map((c) => <CategoryCard key={c.id} cat={c} />)}
          </div>
        </div>

        <div className="space-y-3 border-t pt-4">
          <h3 className="text-xs font-bold text-foreground uppercase tracking-wider flex items-center gap-1.5">
            <Camera className="h-4 w-4 text-brand-secondary" /> Photographs and detected damage
          </h3>
          <p className="text-[11px] text-muted-foreground">
            {a.photos.photoCount} photo(s) uploaded.{" "}
            {a.photos.analysed
              ? `Vehicle in photos: ${a.photos.containsVehicle == null ? "unknown" : a.photos.containsVehicle ? "yes" : "no"}. Clear enough: ${a.photos.imageClear == null ? "unknown" : a.photos.imageClear ? "yes" : "no"}.`
              : "Photos were not analysed."}{" "}
            {a.photos.note}
          </p>
          <p className="text-[11px] text-muted-foreground italic">
            Damage below is what the AI detected in the photographs. It is not proof that the accident happened or of who was at fault, and it is not verified until a person confirms it.
          </p>
          {a.damageItems.length === 0 ? (
            <p className="text-xs text-muted-foreground">No damage was detected in photographs.</p>
          ) : (
            <div className="space-y-2.5">
              {a.damageItems.map((d, i) => (
                <div key={i} className="p-3.5 border rounded-xl bg-background text-xs flex items-start justify-between gap-3">
                  <div className="space-y-0.5">
                    <p className="font-semibold text-foreground">{d.component}</p>
                    <p className="text-muted-foreground text-[11px]">
                      {[d.location, d.damageType].filter(Boolean).join(" · ")}{d.description ? ` — ${d.description}` : ""}
                    </p>
                    <p className="text-[11px] text-muted-foreground">Component confidence: {d.confidence != null ? `${d.confidence}%` : "not given"}</p>
                  </div>
                  <div className="flex flex-col items-end gap-1.5 shrink-0">
                    {d.severity && (
                      <Badge variant={d.severity === "Critical" || d.severity === "High" ? "destructive" : d.severity === "Medium" ? "warning" : "success"} className="text-[10px]">{d.severity}</Badge>
                    )}
                    <Badge variant={d.verification === "HUMAN_VERIFIED" ? "success" : d.verification === "UNCLEAR" ? "warning" : "outline"} className="text-[10px]">
                      {d.verification === "HUMAN_VERIFIED" ? "Human verified" : d.verification === "UNCLEAR" ? "Unclear" : "AI detected"}
                    </Badge>
                    {isAdmin && d.verification !== "HUMAN_VERIFIED" && (
                      <Button size="sm" variant="outline" className="h-6 text-[10px] px-2" disabled={verify.isPending}
                        onClick={() => verify.mutate({ id: claimId, index: i, status: "HUMAN_VERIFIED" })}>
                        <BadgeCheck className="h-3 w-3 mr-1" /> Mark verified
                      </Button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        {a.missingDocuments.length > 0 && (
          <div className="rounded-xl border border-brand-warn/40 bg-brand-warn/5 p-3.5 text-xs space-y-1">
            <p className="font-bold text-foreground flex items-center gap-1.5"><FileWarning className="h-4 w-4 text-brand-warn" /> Missing documents</p>
            <ul className="list-disc pl-5 text-foreground space-y-0.5">{a.missingDocuments.map((m, i) => <li key={i}>{m}</li>)}</ul>
          </div>
        )}
        <div className="rounded-xl border bg-muted/20 p-3.5 text-xs space-y-1">
          <p className="font-bold text-foreground flex items-center gap-1.5"><ClipboardList className="h-4 w-4 text-brand-secondary" /> Recommended next steps</p>
          <ul className="list-disc pl-5 text-foreground space-y-0.5">{a.nextActions.map((m, i) => <li key={i}>{m}</li>)}</ul>
        </div>
      </Card>

      {a.surveyorQuestions.length > 0 && (
        <Card className="border bg-card p-6 rounded-2xl shadow-xs space-y-4">
          <div className="flex items-center justify-between border-b pb-3">
            <div className="flex items-center gap-2">
              <MessageSquare className="h-5 w-5 text-indigo-600 dark:text-indigo-400" />
              <h2 className="text-base font-bold text-foreground">Surveyor Interview & Q&A Prep Guide</h2>
            </div>
            <Badge variant="secondary" className="text-xs font-semibold">AI generated</Badge>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {a.surveyorQuestions.map((q, i) => (
              <div key={i} className="p-4 rounded-2xl border border-indigo-500/20 bg-indigo-500/5 dark:bg-indigo-950/20 space-y-2.5">
                <p className="text-xs font-bold text-indigo-900 dark:text-indigo-300">Surveyor Question #{i + 1}</p>
                <p className="text-sm font-semibold text-foreground leading-snug">&ldquo;{q.question}&rdquo;</p>
                {q.intent && <p className="text-[11px] text-muted-foreground">Why it is asked: {q.intent}</p>}
                {q.recommendedAnswer && (
                  <div className="p-3 rounded-xl bg-background border border-indigo-500/20 text-xs leading-relaxed">
                    <span className="font-bold text-indigo-700 dark:text-indigo-400 block mb-1">How to answer:</span>
                    <span className="text-foreground">{q.recommendedAnswer}</span>
                  </div>
                )}
                {q.documentsToKeepReady.length > 0 && <p className="text-[11px] text-muted-foreground">Keep ready: {q.documentsToKeepReady.join(", ")}</p>}
              </div>
            ))}
          </div>
        </Card>
      )}
    </div>
  );
}

function CalculationCard({ calc }: { calc: CostCalculation }) {
  return (
    <div className="rounded-xl border bg-background p-4 space-y-3 text-xs">
      <div className="flex items-center justify-between">
        <span className="font-bold text-foreground">{calc.label}</span>
        <Badge variant={calc.preliminary ? "warning" : "success"} className="text-[10px]">
          {calc.preliminary ? "Preliminary estimate" : "Based on surveyor-approved cost"}
        </Badge>
      </div>
      <div className="border rounded-lg overflow-hidden">
        {calc.lines.map((l, i) => (
          <div key={i} className="grid grid-cols-[1fr_auto] gap-3 px-3 py-1.5 border-b last:border-0">
            <div>
              <span className="text-foreground">{l.label}</span>
              {l.note && <span className="block text-[10px] text-muted-foreground">{l.note}</span>}
            </div>
            <span className={`font-semibold ${l.amount != null && l.amount < 0 ? "text-destructive" : "text-foreground"}`}>
              {l.amount == null ? "" : l.amount < 0 ? `- ${rupee(-l.amount)}` : rupee(l.amount)}
            </span>
          </div>
        ))}
        <div className="grid grid-cols-[1fr_auto] gap-3 px-3 py-2 bg-muted/40 font-bold">
          <span>{calc.preliminary ? "Preliminary payable amount" : "Payable on the approved cost"}</span>
          <span className="text-brand-primary">{rupee(calc.payable)}</span>
        </div>
      </div>
      {calc.notes.map((n, i) => <p key={i} className="text-[11px] text-muted-foreground">&bull; {n}</p>)}
      <p className="text-[10px] text-muted-foreground italic">
        This is a calculation for review, not a settlement. The final amount is decided after surveyor approval.
      </p>
    </div>
  );
}

export function AssessmentFinancialView({
  a, claimId, isAdmin, canEditQuotation,
}: { a: ClaimAssessmentData; claimId: string; isAdmin: boolean; canEditQuotation: boolean }) {
  const saveGarage = useSaveGarageQuotation();
  const saveSurveyor = useSaveSurveyorApproved();
  const [gAmt, setGAmt] = useState("");
  const [gNote, setGNote] = useState("");
  const [sAmt, setSAmt] = useState("");
  const [sNote, setSNote] = useState("");
  const c = a.costs;

  return (
    <div className="space-y-6">
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <div className="p-4 rounded-xl border bg-muted/20 space-y-1">
          <p className="text-xs text-muted-foreground font-medium">A. AI estimated repair cost</p>
          <p className="text-2xl font-extrabold text-brand-primary">{rupee(c.aiEstimate)}</p>
          {c.aiEstimateSource && <p className="text-[11px] text-muted-foreground">Source: {c.aiEstimateSource}</p>}
          {c.uncertainty && <p className="text-[11px] text-muted-foreground">{c.uncertainty}</p>}
        </div>

        <div className="p-4 rounded-xl border bg-background space-y-2">
          <p className="text-xs text-muted-foreground font-medium">B. Garage repair quotation</p>
          <p className="text-2xl font-extrabold text-foreground">{rupee(c.garageQuotation)}</p>
          {c.garageQuotationNote && <p className="text-[11px] text-muted-foreground">{c.garageQuotationNote}</p>}
          {canEditQuotation && (
            <div className="space-y-1.5 pt-1">
              <Input placeholder="Quotation amount" className="h-8 text-xs" value={gAmt} onChange={(e) => setGAmt(e.target.value)} inputMode="numeric" />
              <Input placeholder="Garage name / note (optional)" className="h-8 text-xs" value={gNote} onChange={(e) => setGNote(e.target.value)} />
              <Button size="sm" className="h-8 text-xs w-full bg-brand-primary" disabled={saveGarage.isPending || !Number(gAmt)}
                onClick={() => saveGarage.mutate({ id: claimId, amount: Number(gAmt), note: gNote || undefined }, { onSuccess: () => { setGAmt(""); setGNote(""); } })}>
                {saveGarage.isPending ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : "Save quotation"}
              </Button>
            </div>
          )}
        </div>

        <div className="p-4 rounded-xl border bg-background space-y-2">
          <p className="text-xs text-muted-foreground font-medium">C. Final surveyor-approved cost</p>
          <p className="text-2xl font-extrabold text-brand-accent">{rupee(c.surveyorApproved)}</p>
          {c.surveyorApprovedNote && <p className="text-[11px] text-muted-foreground">{c.surveyorApprovedNote}</p>}
          {isAdmin ? (
            <div className="space-y-1.5 pt-1">
              <Input placeholder="Approved amount" className="h-8 text-xs" value={sAmt} onChange={(e) => setSAmt(e.target.value)} inputMode="numeric" />
              <Input placeholder="Surveyor note (optional)" className="h-8 text-xs" value={sNote} onChange={(e) => setSNote(e.target.value)} />
              <Button size="sm" className="h-8 text-xs w-full bg-brand-primary" disabled={saveSurveyor.isPending || !Number(sAmt)}
                onClick={() => saveSurveyor.mutate({ id: claimId, amount: Number(sAmt), note: sNote || undefined }, { onSuccess: () => { setSAmt(""); setSNote(""); } })}>
                {saveSurveyor.isPending ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : "Save approved cost"}
              </Button>
            </div>
          ) : (
            !c.surveyorApproved && <p className="text-[11px] text-muted-foreground">Not yet approved by a surveyor.</p>
          )}
        </div>
      </div>

      {c.differences.length > 0 && (
        <div className="rounded-xl border bg-muted/20 p-3.5 text-xs space-y-1">
          <p className="font-bold text-foreground">Differences between the three values</p>
          {c.differences.map((d, i) => <p key={i} className="text-foreground">&bull; {d}</p>)}
          <p className="text-[10px] text-muted-foreground">None of these values replaces another. Each is kept as its own record.</p>
        </div>
      )}

      <div className="space-y-3">
        <h3 className="text-xs font-semibold text-muted-foreground uppercase tracking-wider">How the payable amount is worked out</h3>
        {a.calculations.length === 0 ? (
          <p className="text-xs text-muted-foreground">No repair cost is available to calculate from yet.</p>
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
            {a.calculations.map((calc) => <CalculationCard key={calc.basis} calc={calc} />)}
          </div>
        )}
      </div>

      {a.costComponents.length > 0 && (
        <div className="space-y-3 pt-2 border-t">
          <h3 className="text-xs font-semibold text-muted-foreground uppercase tracking-wider">How each AI estimate was made</h3>
          <div className="border rounded-xl overflow-hidden text-xs">
            <div className="grid grid-cols-[2fr_1fr_1.2fr_3fr] bg-muted/40 p-3 font-semibold text-foreground border-b gap-2">
              <span>Component</span><span>Material</span><span className="text-right">Estimate</span><span>Basis</span>
            </div>
            {a.costComponents.map((c2, i) => (
              <div key={i} className="grid grid-cols-[2fr_1fr_1.2fr_3fr] p-3 border-b last:border-0 gap-2 items-start">
                <span className="font-semibold text-foreground">
                  {c2.component}
                  {c2.covered === false && <Badge variant="destructive" className="ml-1.5 text-[9px]">Not payable</Badge>}
                </span>
                <span className="text-muted-foreground">{c2.materialType || "not stated"}</span>
                <span className="text-right font-bold text-foreground">
                  {rupee(c2.estimatedCost)}
                  {c2.low != null && c2.high != null && <span className="block text-[10px] font-normal text-muted-foreground">{rupee(c2.low)} to {rupee(c2.high)}</span>}
                </span>
                <span className="text-muted-foreground">{c2.basis || "No basis given"}{c2.exclusionReason ? ` (${c2.exclusionReason})` : ""}</span>
              </div>
            ))}
          </div>
          <p className="text-[10px] text-muted-foreground">These are indicative estimates, not workshop quotations.</p>
        </div>
      )}
      {a.policy.zeroDepreciation == null && (
        <p className="text-[11px] text-muted-foreground flex items-center gap-1.5"><Eye className="h-3.5 w-3.5" /> Zero-depreciation cover is not confirmed from the policy document.</p>
      )}
    </div>
  );
}
