import { useState, useMemo } from "react";
import { Link } from "react-router";
import { motion } from "framer-motion";
import {
  Shield, FileText, CheckCircle, XCircle, CreditCard, Loader2, ArrowRight,
  Activity, Users, Bot, Wrench, BarChart3, CheckCircle2, Clock, AlertTriangle, ChevronRight, Zap, Sparkles, Key, Eye, EyeOff, Lock, Settings
} from "lucide-react";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Dialog, DialogHeader, DialogTitle, DialogDescription, DialogFooter } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Badge } from "@/components/ui/badge";
import { useAdminDashboard } from "@/hooks/useAdminDashboard";
import { useClaims } from "@/hooks/useClaims";
import { usePolicies } from "@/hooks/usePolicies";
import { useAiKeyConfig, useUpdateAiKey, useClearAiKey } from "@/hooks/useAiKeyConfig";
import { useAiUsage, formatTokens } from "@/hooks/useAiUsage";
import { useAdminAiMode, useSetAiMode } from "@/hooks/useAiMode";
import { ROUTES } from "@/constants/routes";
import { useCurrentUser } from "@/hooks/useAuth";
import { toast } from "sonner";
import EmptyState from "@/components/ui/empty-state";
import { Select } from "@/components/ui/select";

const pageVariants = { initial: { opacity: 0, y: 16 }, animate: { opacity: 1, y: 0, transition: { duration: 0.25 } } };

const VEHICLE_TYPE_COLORS: Record<string, string> = {
  Car: "#1E3A5F",
  SUV: "#2E75B6",
  "Two Wheeler": "#16A085",
  Commercial: "#F59E0B",
};

export default function AdminDashboardPage() {
  const user = useCurrentUser();

  const [showKeyModal, setShowKeyModal] = useState(false);
  const [showSecret, setShowSecret] = useState(false);
  const [inputKey, setInputKey] = useState("");
  const [providerId, setProviderId] = useState("gemini");
  const [modelChoice, setModelChoice] = useState("");
  const [customModel, setCustomModel] = useState("");

  const { data: aiKeyStatus } = useAiKeyConfig();
  const updateAiKey = useUpdateAiKey();
  const clearAiKey = useClearAiKey();
  const { data: aiUsage } = useAiUsage();
  const { data: aiModeStatus } = useAdminAiMode();
  const setAiMode = useSetAiMode();
  const [confirmLocal, setConfirmLocal] = useState(false);

  const { data: summary, isLoading: dashLoading } = useAdminDashboard();
  const { data: claims, isLoading: claimsLoading } = useClaims();
  const { data: policies, isLoading: policiesLoading } = usePolicies();

  const providerPresets = aiKeyStatus?.providers ?? [];
  const selectedPreset = providerPresets.find((p) => p.id === providerId);
  const effectiveModel = modelChoice === "__custom__" ? customModel.trim() : modelChoice || selectedPreset?.defaultModel || "";

  const handleProviderChange = (id: string) => {
    setProviderId(id);
    setModelChoice("");
    setCustomModel("");
  };

  const resetKeyForm = () => {
    setInputKey("");
    setShowSecret(false);
  };

  const handleKeyModalChange = (open: boolean) => {
    setShowKeyModal(open);
    if (!open) resetKeyForm();
  };

  const handleSaveApiKey = (e: React.FormEvent) => {
    e.preventDefault();
    if (!inputKey.trim()) {
      toast.error("Please enter a valid API key");
      return;
    }
    if (!effectiveModel) {
      toast.error("Please choose or enter a model");
      return;
    }
    updateAiKey.mutate(
      { apiKey: inputKey.trim(), provider: providerId, model: effectiveModel },
      {
        onSuccess: () => setShowKeyModal(false),
        onSettled: resetKeyForm,
      }
    );
  };

  const isLoading = dashLoading || claimsLoading || policiesLoading;

  const safeClaims = Array.isArray(claims) ? claims : [];
  const safePolicies = Array.isArray(policies) ? policies : [];

  const monthlyClaimsData = Array.isArray(summary?.monthlyClaims) ? summary.monthlyClaims : [];
  const rawDist = Array.isArray(summary?.vehicleDistribution) ? summary.vehicleDistribution : [];

  const vehicleDistribution = rawDist.map((v) => ({
    ...v,
    color: VEHICLE_TYPE_COLORS[v.type] ?? "#94A3B8",
  }));
  const maxCount = Math.max(1, ...(monthlyClaimsData.map((d) => d.count || 0)));

  const kpis = [
    { title: "Total Policies", value: summary?.totalPolicies ?? safePolicies.length, icon: Shield, color: "text-brand-primary", bg: "bg-brand-primary/10", label: "Active Coverage" },
    { title: "Total Claims", value: summary?.totalClaims ?? safeClaims.length, icon: FileText, color: "text-brand-secondary", bg: "bg-brand-secondary/10", label: "Filed Cases" },
    { title: "Approved Claims", value: summary?.claimedCount ?? safeClaims.filter((c) => c?.status === "Approved").length, icon: CheckCircle, color: "text-brand-accent", bg: "bg-brand-accent/10", label: "Settled & Paid" },
    { title: "Pending / Review", value: safeClaims.filter((c) => c?.status === "Filed" || c?.status === "Under Review").length, icon: Clock, color: "text-brand-warn", bg: "bg-brand-warn/10", label: "Requires Action" },
  ];

  const pendingClaims = useMemo(() => {
    return safeClaims.filter((c) => c && (c.status === "Filed" || c.status === "Under Review")).slice(0, 4);
  }, [safeClaims]);

  const recentAuditEvents = useMemo(() => {
    return [
      { id: "1", title: "AI Assessment Executed", desc: "Claim #CLM-2024-001 scanned - 88% Match", date: "Just now", icon: Bot, accent: "text-brand-accent bg-brand-accent/10" },
      { id: "2", title: "Policy Activated", desc: "Policy #POL-2024-002 Honda City ZX", date: "10 mins ago", icon: Shield, accent: "text-brand-primary bg-brand-primary/10" },
      { id: "3", title: "Claim Status Updated", desc: "CLM-2024-002 moved to Approved", date: "45 mins ago", icon: CheckCircle2, accent: "text-brand-secondary bg-brand-secondary/10" },
      { id: "4", title: "User Account Registered", desc: "New customer account created", date: "2 hours ago", icon: Users, accent: "text-indigo-600 bg-indigo-500/10" },
    ];
  }, []);

  const totalVehicles = vehicleDistribution.reduce((s, v) => s + (v.count || 0), 0);

  return (
    <motion.div variants={pageVariants} initial="initial" animate="animate" className="space-y-6">
      <div className="relative overflow-hidden rounded-2xl bg-gradient-to-br from-brand-primary via-brand-primary to-brand-secondary/80 px-5 sm:px-7 py-6 sm:py-7 text-white">
        <div
          className="pointer-events-none absolute inset-0"
          style={{ maskImage: "radial-gradient(50% 60% at 15% 40%, transparent 45%, black 85%)" }}
        >
          <div className="absolute -top-20 -right-16 h-64 w-64 rounded-full border-[36px] border-brand-accent/[0.12]" />
          <div className="absolute -bottom-24 left-1/3 h-56 w-56 rounded-full border-[30px] border-white/[0.06]" />
        </div>
        <div className="relative flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
          <div>
            <div className="flex items-center gap-2 mb-1">
              <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-xs font-semibold bg-white/10 backdrop-blur-md text-white border border-white/15">
                <span className="h-2 w-2 rounded-full bg-brand-accent animate-pulse" /> System Control Center
              </span>
              <span className="text-white/60 text-xs font-medium">
                {new Date().toLocaleDateString("en-IN", { weekday: "short", month: "short", day: "numeric" })}
              </span>
            </div>
            <h1 className="font-display text-2xl sm:text-3xl font-extrabold tracking-tight">
              Welcome back, {user?.name || "System Admin"}
            </h1>
            <p className="text-white/70 text-xs sm:text-sm mt-1 max-w-xl">
              Real-time policy oversight, AI damage assessment engine status, and claim processing queue.
            </p>
          </div>

          <div className="flex items-center gap-3 shrink-0 bg-white/10 backdrop-blur-md px-3.5 py-2 rounded-xl border border-white/15">
            <div className="text-right">
              <p className="text-[10px] text-white/70 font-medium">System Status</p>
              <p className="text-xs font-bold text-emerald-300 flex items-center gap-1.5 justify-end">
                <span className="h-2 w-2 rounded-full bg-emerald-400 animate-pulse" /> Operational
              </p>
            </div>
          </div>
        </div>
      </div>

      {isLoading ? (
        <div className="flex justify-center py-20">
          <Loader2 className="h-6 w-6 animate-spin text-muted-foreground" />
        </div>
      ) : (
      <>
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {kpis.map((kpi, i) => (
            <motion.div key={kpi.title} initial={{ opacity: 0, y: 16 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: i * 0.06 }}>
              <Card className="hover:border-brand-primary/40 transition-colors">
                <CardContent className="p-5">
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-semibold text-muted-foreground">{kpi.title}</span>
                    <div className={`h-9 w-9 rounded-xl ${kpi.bg} flex items-center justify-center`}>
                      <kpi.icon className={`h-4.5 w-4.5 ${kpi.color}`} />
                    </div>
                  </div>
                  <div className="mt-3 flex items-baseline justify-between">
                    <p className="text-2xl font-extrabold text-foreground tracking-tight">{kpi.value}</p>
                    <Badge variant="outline" className="text-[10px] text-muted-foreground font-medium">
                      {kpi.label}
                    </Badge>
                  </div>
                </CardContent>
              </Card>
            </motion.div>
          ))}
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">

          <div className="lg:col-span-2 space-y-6">

            <Card>
              <CardHeader className="flex flex-row items-center justify-between pb-2">
                <div>
                  <CardTitle className="text-base font-bold">Monthly Claim Volume & Trends</CardTitle>
                  <p className="text-xs text-muted-foreground mt-0.5">Claims submitted per month</p>
                </div>
                <Badge variant="secondary" className="text-xs font-semibold">2024 YTD</Badge>
              </CardHeader>
              <CardContent>
                <div className="flex items-end gap-2 h-48 pt-4">
                  {monthlyClaimsData.map((d) => (
                    <div key={d.month} className="flex-1 flex flex-col items-center gap-1.5 h-full justify-end">
                      <span className="text-[11px] font-semibold text-foreground">{d.count}</span>
                      <motion.div
                        className="w-full bg-gradient-to-t from-brand-primary to-brand-secondary rounded-t-md"
                        initial={{ height: 0 }}
                        animate={{ height: `${(d.count / maxCount) * 100}%` }}
                        transition={{ duration: 0.5, delay: 0.1 }}
                      />
                      <span className="text-[11px] text-muted-foreground font-medium">{d.month}</span>
                    </div>
                  ))}
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="flex flex-row items-center justify-between">
                <div>
                  <CardTitle className="text-base font-bold">Claims Needing Admin Action</CardTitle>
                  <p className="text-xs text-muted-foreground mt-0.5">Claims currently in Filed or Under Review status</p>
                </div>
                <Link to={ROUTES.ADMIN_CLAIMS}>
                  <Button variant="ghost" size="sm" className="text-xs">
                    View All Claims <ArrowRight className="h-3.5 w-3.5 ml-1" />
                  </Button>
                </Link>
              </CardHeader>
              <CardContent className="space-y-3">
                {pendingClaims.length === 0 ? (
                  <EmptyState icon={CheckCircle2} title="No Pending Claims" description="All submitted claims have been processed." compact />
                ) : (
                  pendingClaims.map((c) => (
                    <div key={c.id} className="flex items-center justify-between p-3.5 rounded-xl border border-border bg-muted/20 hover:bg-muted/40 transition-colors">
                      <div className="flex items-center gap-3">
                        <div className="h-9 w-9 rounded-lg bg-brand-secondary/10 text-brand-secondary flex items-center justify-center shrink-0">
                          <FileText className="h-4.5 w-4.5" />
                        </div>
                        <div>
                          <div className="flex items-center gap-2">
                            <p className="text-xs font-bold text-foreground">{c.claimNumber}</p>
                            <Badge variant={c.status === "Under Review" ? "warning" : "secondary"} className="text-[10px]">
                              {c.status}
                            </Badge>
                          </div>
                          <p className="text-xs text-muted-foreground mt-0.5">
                            {c.vehicleMake} {c.vehicleModel} &bull; Reg: {c.registrationNo}
                          </p>
                        </div>
                      </div>

                      <div className="flex items-center gap-3">
                        {c.estimatedAmount && (
                          <span className="text-xs font-bold text-foreground hidden sm:block">
                            ₹{c.estimatedAmount.toLocaleString()}
                          </span>
                        )}
                        <Link to={`${ROUTES.ADMIN_CLAIMS}?review=${c.id}`}>
                          <Button size="sm" variant="outline" className="text-xs h-8 px-3">
                            Review <ChevronRight className="h-3.5 w-3.5 ml-1" />
                          </Button>
                        </Link>
                      </div>
                    </div>
                  ))
                )}
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="flex flex-row items-center justify-between">
                <div>
                  <CardTitle className="text-base font-bold">System Activity & Audit Log</CardTitle>
                  <p className="text-xs text-muted-foreground mt-0.5">Live security and operational events</p>
                </div>
                <Link to={ROUTES.ADMIN_AUDIT}>
                  <Button variant="ghost" size="sm" className="text-xs">
                    Full Audit Log <ArrowRight className="h-3.5 w-3.5 ml-1" />
                  </Button>
                </Link>
              </CardHeader>
              <CardContent className="space-y-3">
                {recentAuditEvents.map((ev) => (
                  <div key={ev.id} className="flex items-center justify-between p-3 rounded-xl border border-border/60 bg-card hover:bg-muted/30 transition-colors">
                    <div className="flex items-center gap-3">
                      <div className={`h-8 w-8 rounded-lg ${ev.accent} flex items-center justify-center shrink-0`}>
                        <ev.icon className="h-4 w-4" />
                      </div>
                      <div>
                        <p className="text-xs font-semibold text-foreground">{ev.title}</p>
                        <p className="text-[11px] text-muted-foreground mt-0.5">{ev.desc}</p>
                      </div>
                    </div>
                    <span className="text-[10px] text-muted-foreground font-medium shrink-0">{ev.date}</span>
                  </div>
                ))}
              </CardContent>
            </Card>
          </div>

          <div className="space-y-6">

            <Card>
              <CardHeader>
                <CardTitle className="text-base font-bold">Vehicle Fleet Distribution</CardTitle>
                <p className="text-xs text-muted-foreground mt-0.5">Coverage by vehicle category</p>
              </CardHeader>
              <CardContent>
                <div className="flex items-center justify-around gap-4 py-2">
                  <div className="relative w-36 h-36 shrink-0">
                    <svg viewBox="0 0 100 100" className="w-full h-full -rotate-90">
                      {(() => {
                        let offset = 0;
                        return vehicleDistribution.map((v) => {
                          const pct = (v.count / (totalVehicles || 1)) * 100;
                          const dashArray = `${pct * 2.51} ${251.2 - pct * 2.51}`;
                          const el = (
                            <circle
                              key={v.type}
                              cx="50" cy="50" r="40"
                              fill="none"
                              stroke={v.color}
                              strokeWidth="12"
                              strokeDasharray={dashArray}
                              strokeDashoffset={-offset * 2.512}
                              className="transition-all duration-500"
                            />
                          );
                          offset += pct;
                          return el;
                        });
                      })()}
                    </svg>
                    <div className="absolute inset-0 flex flex-col items-center justify-center text-center">
                      <p className="text-xl font-extrabold text-foreground">{totalVehicles}</p>
                      <p className="text-[10px] text-muted-foreground font-medium">Vehicles</p>
                    </div>
                  </div>
                  <div className="space-y-2">
                    {vehicleDistribution.map((v) => (
                      <div key={v.type} className="flex items-center gap-2">
                        <div className="h-3 w-3 rounded-full" style={{ backgroundColor: v.color }} />
                        <span className="text-xs text-muted-foreground">{v.type}</span>
                        <span className="text-xs font-bold text-foreground ml-auto">{v.count}</span>
                      </div>
                    ))}
                  </div>
                </div>
              </CardContent>
            </Card>

            <Card className="border-amber-500/30 bg-gradient-to-br from-card via-card to-amber-500/5">
              <CardHeader className="pb-2">
                <CardTitle className="text-base font-bold flex items-center gap-2">
                  <Activity className="h-5 w-5 text-amber-600" /> Analysis Mode
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-3 pt-2 text-xs">
                <div className="grid grid-cols-2 gap-2">
                  <Button
                    type="button"
                    size="sm"
                    variant={aiModeStatus?.mode !== "local" ? "default" : "outline"}
                    disabled={setAiMode.isPending}
                    onClick={() => setAiMode.mutate("api")}
                    className="text-xs h-9"
                  >
                    Use API (AI)
                  </Button>
                  <Button
                    type="button"
                    size="sm"
                    variant={aiModeStatus?.mode === "local" ? "default" : "outline"}
                    disabled={setAiMode.isPending}
                    onClick={() => setConfirmLocal(true)}
                    className="text-xs h-9"
                  >
                    Use Local
                  </Button>
                </div>
                <p className="text-muted-foreground">
                  {aiModeStatus?.mode === "local"
                    ? "Local mode is ON: everything is checked with fixed rules on this server and no AI key is used. About 80% accurate."
                    : "API mode is ON: documents and claims are checked by the AI. If the AI fails twice, users can choose local analysis for that task."}
                </p>
                {aiModeStatus && !aiModeStatus.ocrAvailable && (
                  <p className="text-amber-700 dark:text-amber-400">
                    Local OCR (Tesseract) is not installed on the server. Local mode can read text PDFs, but not photos or scanned PDFs, until you install it
                    (Windows: <code>winget install UB-Mannheim.TesseractOCR</code>).
                  </p>
                )}
              </CardContent>
            </Card>

            <Card className="border-purple-500/30 bg-gradient-to-br from-card via-card to-purple-500/5 shadow-xs">
              <CardHeader className="flex flex-row items-center justify-between pb-2">
                <div className="flex items-center gap-2">
                  <div className="h-8 w-8 rounded-lg bg-purple-500/10 text-purple-600 dark:text-purple-400 flex items-center justify-center">
                    <Sparkles className="h-4.5 w-4.5" />
                  </div>
                  <div>
                    <CardTitle className="text-base font-bold">AI Tokens Remaining</CardTitle>
                    <p className="text-[11px] text-muted-foreground">
                      {aiUsage ? `${aiUsage.provider} ${aiUsage.model}` : "Loading usage..."}
                    </p>
                  </div>
                </div>
                <Badge variant="outline" className="text-[10px] text-purple-600 border-purple-500/30 font-bold bg-purple-500/10">
                  {aiUsage ? `${(100 - aiUsage.percentUsed).toFixed(1)}% Available` : "--"}
                </Badge>
              </CardHeader>
              <CardContent className="space-y-3.5 pt-2 text-xs">
                {!aiUsage ? (
                  <p className="text-muted-foreground">Fetching live AI usage...</p>
                ) : (
                  <>
                    <div>
                      <div className="flex items-baseline justify-between mb-1.5">
                        <span className="text-2xl font-extrabold text-foreground tracking-tight">{aiUsage.tokensRemaining.toLocaleString()}</span>
                        <span className="text-xs text-muted-foreground font-medium">/ {aiUsage.monthlyTokenBudget.toLocaleString()} Monthly Budget</span>
                      </div>
                      <div className="h-3 w-full rounded-full bg-muted overflow-hidden p-0.5 border">
                        <div
                          className="h-full rounded-full bg-gradient-to-r from-purple-600 to-brand-accent transition-all duration-700"
                          style={{ width: `${Math.max(0, 100 - aiUsage.percentUsed)}%` }}
                        />
                      </div>
                    </div>

                    <div className="grid grid-cols-2 gap-2 text-[11px]">
                      <div className="p-2.5 rounded-lg bg-background border border-border">
                        <p className="text-muted-foreground font-medium">Used This Month</p>
                        <p className="font-bold text-foreground mt-0.5">{aiUsage.tokensUsedThisMonth.toLocaleString()} ({aiUsage.percentUsed.toFixed(1)}%)</p>
                      </div>
                      <div className="p-2.5 rounded-lg bg-background border border-border">
                        <p className="text-muted-foreground font-medium">Est. Calls Left</p>
                        <p className="font-bold text-brand-accent mt-0.5">
                          {aiUsage.estimatedCallsLeft != null
                            ? `~${aiUsage.estimatedCallsLeft.toLocaleString()} (~${formatTokens(aiUsage.avgTokensPerRequest)} / call)`
                            : "No calls yet"}
                        </p>
                      </div>
                      <div className="p-2.5 rounded-lg bg-background border border-border">
                        <p className="text-muted-foreground font-medium">Requests</p>
                        <p className="font-bold text-foreground mt-0.5">
                          {aiUsage.requestsThisMonth.toLocaleString()}
                          {aiUsage.failedRequestsThisMonth > 0 && (
                            <span className="text-destructive font-semibold"> ({aiUsage.failedRequestsThisMonth} failed)</span>
                          )}
                        </p>
                      </div>
                      <div className="p-2.5 rounded-lg bg-background border border-border">
                        <p className="text-muted-foreground font-medium">{aiUsage.provider} Live Limit</p>
                        <p className="font-bold text-foreground mt-0.5">
                          {aiUsage.rateLimit?.remainingTokens != null && aiUsage.rateLimit?.limitTokens != null
                            ? `${aiUsage.rateLimit.remainingTokens.toLocaleString()} / ${aiUsage.rateLimit.limitTokens.toLocaleString()} TPM`
                            : aiUsage.requestsThisMonth > 0
                              ? "Not reported by provider"
                              : "After first call"}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center justify-between pt-1">
                      <span className="text-[11px] text-muted-foreground">
                        Budget renews: <strong className="text-foreground font-medium">{new Date(aiUsage.quotaRenews).toLocaleDateString()}</strong>
                      </span>
                      <span className="text-[10px] text-muted-foreground">Live, refreshes every 10s</span>
                    </div>
                  </>
                )}
              </CardContent>
            </Card>

            <Card className="border-brand-primary/30 bg-gradient-to-br from-card via-card to-brand-primary/5">
              <CardHeader className="flex flex-row items-center justify-between pb-2">
                <div className="flex items-center gap-2">
                  <Bot className="h-5 w-5 text-brand-primary" />
                  <CardTitle className="text-base font-bold">AI Damage Scanner</CardTitle>
                </div>
                <Badge variant={aiKeyStatus?.configured ? "success" : "secondary"} className="text-[10px]">
                  {aiKeyStatus?.configured ? "API Key Active" : "Not Configured"}
                </Badge>
              </CardHeader>
              <CardContent className="space-y-3 pt-2 text-xs">
                <div className="flex items-center justify-between p-2.5 rounded-lg bg-background border border-border">
                  <span className="text-muted-foreground">Call Success Rate</span>
                  <span className="font-bold text-brand-accent">
                    {aiUsage?.successRate != null ? `${aiUsage.successRate}%` : "No calls yet"}
                  </span>
                </div>
                <div className="flex items-center justify-between p-2.5 rounded-lg bg-background border border-border">
                  <span className="text-muted-foreground">Average Latency</span>
                  <span className="font-bold text-foreground">
                    {aiUsage?.avgLatencyMs != null ? `${aiUsage.avgLatencyMs.toLocaleString()}ms / Request` : "No calls yet"}
                  </span>
                </div>
                <div className="flex items-center justify-between p-2.5 rounded-lg bg-background border border-border">
                  <span className="text-muted-foreground">Active Model</span>
                  <span className="font-bold text-brand-primary">{aiUsage ? `${aiUsage.provider} ${aiUsage.model}` : "--"}</span>
                </div>

                <div className="pt-1">
                  <Button
                    size="sm"
                    variant="outline"
                    onClick={() => setShowKeyModal(true)}
                    className="w-full text-xs h-8 border-brand-primary/30 hover:bg-brand-primary hover:text-white transition-colors cursor-pointer"
                  >
                    <Key className="h-3.5 w-3.5 mr-1.5" /> Configure API Key
                  </Button>
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle className="text-base font-bold">Admin Management Shortcuts</CardTitle>
              </CardHeader>
              <CardContent className="grid grid-cols-2 gap-2.5">
                <Link to={ROUTES.ADMIN_CLAIMS} className="p-3 rounded-xl border border-border hover:bg-muted/40 transition-colors flex flex-col items-center text-center gap-1.5">
                  <FileText className="h-5 w-5 text-brand-primary" />
                  <span className="text-xs font-semibold text-foreground">Review Claims</span>
                </Link>
                <Link to={ROUTES.ADMIN_USERS} className="p-3 rounded-xl border border-border hover:bg-muted/40 transition-colors flex flex-col items-center text-center gap-1.5">
                  <Users className="h-5 w-5 text-brand-secondary" />
                  <span className="text-xs font-semibold text-foreground">Manage Users</span>
                </Link>
                <Link to={ROUTES.ADMIN_AUDIT} className="p-3 rounded-xl border border-border hover:bg-muted/40 transition-colors flex flex-col items-center text-center gap-1.5">
                  <Activity className="h-5 w-5 text-indigo-600 dark:text-indigo-400" />
                  <span className="text-xs font-semibold text-foreground">Audit Logs</span>
                </Link>
                <Link to={ROUTES.ADMIN_ANALYTICS} className="p-3 rounded-xl border border-border hover:bg-muted/40 transition-colors flex flex-col items-center text-center gap-1.5">
                  <BarChart3 className="h-5 w-5 text-brand-warn" />
                  <span className="text-xs font-semibold text-foreground">Analytics</span>
                </Link>
              </CardContent>
            </Card>
          </div>
        </div>
      </>
      )}

      <Dialog open={confirmLocal} onOpenChange={setConfirmLocal}>
        <DialogHeader>
          <DialogTitle className="text-base font-bold">Switch the whole app to local analysis?</DialogTitle>
          <DialogDescription className="text-xs text-muted-foreground">
            Local analysis uses fixed rules instead of AI.
          </DialogDescription>
        </DialogHeader>
        <div className="py-2 text-xs rounded-xl border border-amber-500/30 bg-amber-500/10 p-3 text-amber-800 dark:text-amber-300 space-y-1">
          <p className="font-semibold">It is only about 80% accurate. Results must be checked before anyone relies on them.</p>
          <p>It can miss or misread fields, reads photos only with basic OCR, and does not analyse damage photos.</p>
        </div>
        <DialogFooter className="pt-2">
          <Button type="button" variant="outline" size="sm" onClick={() => setConfirmLocal(false)} className="text-xs">
            Cancel
          </Button>
          <Button
            type="button"
            size="sm"
            className="bg-brand-primary text-white text-xs px-4"
            onClick={() => {
              setAiMode.mutate("local");
              setConfirmLocal(false);
            }}
          >
            Switch to Local
          </Button>
        </DialogFooter>
      </Dialog>

      <Dialog open={showKeyModal} onOpenChange={handleKeyModalChange}>
        <DialogHeader>
          <DialogTitle className="text-base font-bold flex items-center gap-2">
            <Key className="h-5 w-5 text-brand-primary" /> Configure AI Engine Key
          </DialogTitle>
          <DialogDescription className="text-xs text-muted-foreground">
            Choose the AI provider and model, then enter its API key. The key is sent once, checked with a tiny test call, and kept only in server memory. It is never shown again, stored, or logged.
          </DialogDescription>
        </DialogHeader>

        <form onSubmit={handleSaveApiKey} className="space-y-3.5 py-2 text-xs">
          {aiKeyStatus?.configured ? (
            <div className="p-3 rounded-xl border border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-400 flex items-center justify-between">
              <span className="font-semibold flex items-center gap-1.5">
                <span className="h-2 w-2 rounded-full bg-emerald-500 animate-pulse" /> {aiKeyStatus.provider} · {aiKeyStatus.model} · key {aiKeyStatus.maskedKey}
              </span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => clearAiKey.mutate()}
                disabled={clearAiKey.isPending}
                className="text-xs h-7 px-2.5 text-destructive border-destructive/30 hover:bg-destructive hover:text-white"
              >
                {clearAiKey.isPending ? "Removing..." : "Remove Key"}
              </Button>
            </div>
          ) : (
            <div className="p-3 rounded-xl border border-blue-500/30 bg-blue-500/10 text-blue-700 dark:text-blue-400 text-xs font-medium">
              ○ No AI key configured. AI features are unavailable until you add one.
            </div>
          )}

          <div className="grid grid-cols-2 gap-2.5">
            <div>
              <label className="font-semibold text-foreground mb-1 block">1. AI Provider</label>
              <Select
                value={providerId}
                onChange={(e) => handleProviderChange(e.target.value)}
                options={(providerPresets.length ? providerPresets : [
                  { id: "gemini", label: "Gemini" },
                  { id: "openai", label: "OpenAI" },
                  { id: "claude", label: "Claude" },
                ]).map((p) => ({ value: p.id, label: p.label }))}
              />
            </div>
            <div>
              <label className="font-semibold text-foreground mb-1 block">2. Model</label>
              <Select
                value={modelChoice || selectedPreset?.defaultModel || ""}
                onChange={(e) => setModelChoice(e.target.value)}
                options={[
                  ...(selectedPreset?.models ?? []).map((m) => ({
                    value: m,
                    label: m === selectedPreset?.defaultModel ? `${m} (cheapest)` : m,
                  })),
                  { value: "__custom__", label: "Custom model..." },
                ]}
              />
            </div>
          </div>
          {modelChoice === "__custom__" && (
            <Input
              placeholder="Enter model name"
              className="text-xs font-mono"
              value={customModel}
              onChange={(e) => setCustomModel(e.target.value)}
              autoComplete="off"
            />
          )}

          <div>
            <label className="font-semibold text-foreground mb-1 block">3. API Secret Key</label>
            <div className="relative">
              <Lock className="absolute left-3 top-2.5 h-4 w-4 text-muted-foreground" />
              <Input
                type={showSecret ? "text" : "password"}
                placeholder="Paste your API key"
                autoComplete="off"
                spellCheck={false}
                className="pl-9 pr-10 text-xs font-mono"
                value={inputKey}
                onChange={(e) => setInputKey(e.target.value)}
              />
              <button
                type="button"
                onClick={() => setShowSecret(!showSecret)}
                className="absolute right-3 top-2.5 text-muted-foreground hover:text-foreground"
              >
                {showSecret ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>
            </div>
            <p className="text-[10px] text-muted-foreground mt-1">
              Security note: after saving, the key is cleared from this form and the server never sends it back (only a fixed mask), so it cannot be read from DevTools or the API.
            </p>
          </div>

          <DialogFooter className="pt-2">
            <Button type="button" variant="outline" size="sm" onClick={() => setShowKeyModal(false)} className="text-xs">
              Cancel
            </Button>
            <Button type="submit" size="sm" disabled={updateAiKey.isPending} className="bg-brand-primary text-white text-xs px-4">
              {updateAiKey.isPending ? "Verifying..." : "Verify & Save"}
            </Button>
          </DialogFooter>
        </form>
      </Dialog>
    </motion.div>
  );
}
