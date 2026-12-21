import { useState, useSyncExternalStore } from "react";
import { AlertTriangle } from "lucide-react";
import { Dialog, DialogHeader, DialogTitle, DialogDescription, DialogFooter } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import {
  subscribeFallback,
  getFallbackPrompt,
  dismissFallback,
  acceptLocalFallback,
  FAILURES_BEFORE_OFFER,
} from "@/lib/aiFallbackStore";

export default function LocalFallbackDialog() {
  const prompt = useSyncExternalStore(subscribeFallback, getFallbackPrompt);
  const [understood, setUnderstood] = useState(false);

  const close = () => {
    setUnderstood(false);
    dismissFallback();
  };

  const accept = () => {
    setUnderstood(false);
    acceptLocalFallback();
  };

  return (
    <Dialog open={!!prompt} onOpenChange={(open) => !open && close()}>
      <DialogHeader>
        <DialogTitle className="text-base font-bold flex items-center gap-2">
          <AlertTriangle className="h-5 w-5 text-amber-500" /> AI failed {FAILURES_BEFORE_OFFER} times. Use local analysis?
        </DialogTitle>
        <DialogDescription className="text-xs text-muted-foreground">
          Last error: {prompt?.reason}
        </DialogDescription>
      </DialogHeader>

      <div className="space-y-3 py-2 text-xs">
        <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 p-3 text-amber-800 dark:text-amber-300 space-y-1.5">
          <p className="font-semibold">Local analysis is only about 80% accurate. Check every value before you rely on it.</p>
          <ul className="list-disc pl-4 space-y-0.5">
            <li>It uses fixed rules instead of AI, so it can miss or misread fields.</li>
            <li>Photos and scanned PDFs are read with basic OCR, and damage photos are not analysed.</li>
            <li>Repair costs and risk scores are rough estimates.</li>
          </ul>
        </div>

        <label className="flex items-start gap-2 cursor-pointer">
          <Checkbox checked={understood} onCheckedChange={setUnderstood} className="mt-0.5" />
          <span className="text-foreground">I understand the limits and I will check the results before using them.</span>
        </label>
      </div>

      <DialogFooter className="pt-1">
        <Button type="button" variant="outline" size="sm" onClick={close} className="text-xs">
          Not now
        </Button>
        <Button type="button" size="sm" disabled={!understood} onClick={accept} className="bg-brand-primary text-white text-xs px-4">
          Use local analysis
        </Button>
      </DialogFooter>
    </Dialog>
  );
}
