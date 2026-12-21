import { afterEach, describe, expect, it, vi } from "vitest";
import { act, fireEvent, render, screen } from "@testing-library/react";
import LocalFallbackDialog from "@/components/ai/LocalFallbackDialog";
import { dismissFallback, reportAiFailure } from "@/lib/aiFallbackStore";

afterEach(() => {
  act(() => dismissFallback());
});

function failTwice(key: string, run = vi.fn(), reason = "Gemini returned HTTP 503.") {
  act(() => {
    reportAiFailure(key, "first", run);
    reportAiFailure(key, reason, run);
  });
  return run;
}

describe("LocalFallbackDialog", () => {
  it("is hidden until the AI has failed twice", () => {
    render(<LocalFallbackDialog />);
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    act(() => reportAiFailure("t-once", "first failure", vi.fn()));
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });

  it("opens after the second failure and shows the real reason", () => {
    render(<LocalFallbackDialog />);
    failTwice("t-open");
    expect(screen.getByRole("dialog")).toBeInTheDocument();
    expect(screen.getByText(/AI failed 2 times/)).toBeInTheDocument();
    expect(screen.getByText(/Gemini returned HTTP 503\./)).toBeInTheDocument();
  });

  it("states the limits and the 80% accuracy before anything runs", () => {
    render(<LocalFallbackDialog />);
    failTwice("t-warn");
    expect(screen.getByText(/only about 80% accurate/)).toBeInTheDocument();
    expect(screen.getByText(/Check every value before you rely on it/)).toBeInTheDocument();
    expect(screen.getByText(/damage photos are not analysed/)).toBeInTheDocument();
  });

  it("will not run local analysis until the person ticks that they understand", () => {
    render(<LocalFallbackDialog />);
    const run = failTwice("t-tick");
    const go = screen.getByRole("button", { name: "Use local analysis" });
    expect(go).toBeDisabled();
    fireEvent.click(go);
    expect(run).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("checkbox"));
    expect(go).toBeEnabled();
  });

  it("runs the local retry exactly once and closes", async () => {
    render(<LocalFallbackDialog />);
    const run = failTwice("t-run");
    fireEvent.click(screen.getByRole("checkbox"));
    fireEvent.click(screen.getByRole("button", { name: "Use local analysis" }));
    expect(run).toHaveBeenCalledTimes(1);
    await vi.waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
  });

  it("'Not now' closes without running anything", async () => {
    render(<LocalFallbackDialog />);
    const run = failTwice("t-no");
    fireEvent.click(screen.getByText("Not now"));
    expect(run).not.toHaveBeenCalled();
    await vi.waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
  });

  it("forgets the tick when it is reopened", async () => {
    render(<LocalFallbackDialog />);
    failTwice("t-forget-a");
    fireEvent.click(screen.getByRole("checkbox"));
    fireEvent.click(screen.getByText("Not now"));
    await vi.waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    failTwice("t-forget-b");
    expect(screen.getByRole("button", { name: "Use local analysis" })).toBeDisabled();
  });
});
