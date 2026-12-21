import { useState } from "react";
import { describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import { Checkbox } from "@/components/ui/checkbox";
import { Dialog, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Select } from "@/components/ui/select";
import { Badge } from "@/components/ui/badge";
import ErrorBoundary from "@/components/ErrorBoundary";

describe("Checkbox", () => {
  it("toggles through onCheckedChange and exposes its state to assistive tech", () => {
    const onChange = vi.fn();
    render(<Checkbox checked={false} onCheckedChange={onChange} />);
    const box = screen.getByRole("checkbox");
    expect(box).toHaveAttribute("aria-checked", "false");
    fireEvent.click(box);
    expect(onChange).toHaveBeenCalledWith(true);
  });

  it("does nothing when disabled", () => {
    const onChange = vi.fn();
    render(<Checkbox checked={false} onCheckedChange={onChange} disabled />);
    fireEvent.click(screen.getByRole("checkbox"));
    expect(onChange).not.toHaveBeenCalled();
  });
});

describe("Dialog", () => {
  function Harness() {
    const [open, setOpen] = useState(true);
    return (
      <Dialog open={open} onOpenChange={setOpen}>
        <DialogHeader><DialogTitle>Hello dialog</DialogTitle></DialogHeader>
      </Dialog>
    );
  }

  it("renders when open and closes on Escape", async () => {
    render(<Harness />);
    expect(screen.getByRole("dialog")).toBeInTheDocument();
    expect(screen.getByText("Hello dialog")).toBeInTheDocument();
    fireEvent.keyDown(document, { key: "Escape" });
    await vi.waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
  });

  it("renders nothing when closed", () => {
    render(<Dialog open={false} onOpenChange={() => {}}><DialogTitle>Hidden</DialogTitle></Dialog>);
    expect(screen.queryByText("Hidden")).not.toBeInTheDocument();
  });
});

describe("Select", () => {
  const options = [{ value: "a", label: "Alpha" }, { value: "b", label: "Beta" }];

  it("shows the selected label and reports a new choice as a change event", () => {
    const onChange = vi.fn();
    render(<Select value="a" onChange={onChange} options={options} />);
    expect(screen.getByText("Alpha")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("combobox"));
    fireEvent.click(screen.getByText("Beta"));
    expect(onChange).toHaveBeenCalledWith({ target: { value: "b" } });
  });

  it("shows the placeholder when nothing is selected", () => {
    render(<Select value="" onChange={() => {}} options={options} placeholder="Pick one" />);
    expect(screen.getByText("Pick one")).toBeInTheDocument();
  });
});

describe("Badge", () => {
  it("renders its text with the chosen variant styling", () => {
    render(<Badge variant="destructive">Failed</Badge>);
    expect(screen.getByText("Failed").className).toContain("destructive");
  });
});

describe("ErrorBoundary", () => {
  it("shows a friendly message instead of a blank page when a child crashes", () => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    function Boom(): never {
      throw new Error("kaboom");
    }
    render(<ErrorBoundary><Boom /></ErrorBoundary>);
    expect(screen.getByText("Something went wrong")).toBeInTheDocument();
  });

  it("renders children normally when nothing is wrong", () => {
    render(<ErrorBoundary><p>all good</p></ErrorBoundary>);
    expect(screen.getByText("all good")).toBeInTheDocument();
  });
});
