export interface LocalFallbackPrompt {
  key: string;
  reason: string;
  runLocal: () => void;
}

export const FAILURES_BEFORE_OFFER = 2;

let current: LocalFallbackPrompt | null = null;
const failures = new Map<string, number>();
const listeners = new Set<() => void>();

const emit = () => listeners.forEach((l) => l());

export const subscribeFallback = (l: () => void) => {
  listeners.add(l);
  return () => {
    listeners.delete(l);
  };
};

export const getFallbackPrompt = () => current;

export function reportAiFailure(key: string, reason: string, runLocal: () => void) {
  const count = (failures.get(key) ?? 0) + 1;
  failures.set(key, count);
  if (count >= FAILURES_BEFORE_OFFER) {
    current = { key, reason, runLocal };
    emit();
  }
}

export function reportAiSuccess(key: string) {
  failures.delete(key);
}

export function dismissFallback() {
  current = null;
  emit();
}

export function acceptLocalFallback() {
  const prompt = current;
  if (prompt) failures.delete(prompt.key);
  current = null;
  emit();
  prompt?.runLocal();
}
