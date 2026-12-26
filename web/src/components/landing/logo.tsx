import { WalletCards } from "lucide-react";

export function Logo() {
  return (
    <a className="logo" href="#top" aria-label="DayBook home">
      <span className="logo-mark" aria-hidden="true">
        <WalletCards />
      </span>
      <span>
        Day<span className="accent">Book</span>
      </span>
    </a>
  );
}
