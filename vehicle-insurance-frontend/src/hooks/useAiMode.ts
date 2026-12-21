import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api";
import { toast } from "sonner";

export type AiMode = "api" | "local";

export interface AdminAiModeStatus {
  mode: AiMode;
  ocrAvailable: boolean;
}

export function useAdminAiMode() {
  return useQuery({
    queryKey: ["aiMode", "admin"],
    queryFn: () => apiFetch("/admin/settings/ai-mode") as Promise<AdminAiModeStatus>,
  });
}

export function useSetAiMode() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (mode: AiMode) =>
      apiFetch("/admin/settings/ai-mode", {
        method: "PUT",
        body: JSON.stringify({ mode }),
      }) as Promise<AdminAiModeStatus>,
    onSuccess: (res) => {
      qc.invalidateQueries({ queryKey: ["aiMode"] });
      toast.success(res.mode === "local" ? "Local analysis is now the default." : "AI (API) analysis is now the default.");
    },
    onError: (err: Error) => toast.error(err.message),
  });
}

export function useAiMode() {
  return useQuery({
    queryKey: ["aiMode", "user"],
    queryFn: () => apiFetch("/ai/mode") as Promise<{ mode: AiMode }>,
    staleTime: 30_000,
  });
}
