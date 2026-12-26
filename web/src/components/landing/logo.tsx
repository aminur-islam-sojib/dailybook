import { WalletCards } from "lucide-react";

export function Logo() {
  return (
    <a className="inline-flex flex-none items-center gap-2.5 text-xl font-bold tracking-[-0.04em] max-[600px]:text-lg" href="#top" aria-label="DayBook home">
      <span className="grid size-[38px] place-items-center rounded-xl bg-day-orange text-white max-[600px]:size-[34px]" aria-hidden="true">
        <WalletCards className="size-[23px] stroke-[2.4]" />
      </span>
      <span>
        Day<span className="text-day-orange-text">Book</span>
      </span>
    </a>
  );
}
