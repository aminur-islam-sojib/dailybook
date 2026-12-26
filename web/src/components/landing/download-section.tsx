import { ArrowDownToLine, WalletCards } from "lucide-react";
import { downloadUrl } from "./constants";

export function DownloadSection() {
  return (
    <section id="download" className="px-5 pb-30 sm:px-10 lg:-mt-20">
      <div className="reveal mx-auto flex   flex-col items-center gap-6 rounded-[32px] bg-day-peach p-8 text-center md:flex-row md:px-12 md:py-10 md:text-left">
        <span className="grid size-20 flex-none place-items-center rounded-3xl bg-day-orange text-white shadow-[0_12px_28px_rgba(255,98,0,0.3)] md:size-24">
          <WalletCards className="size-11 md:size-14" aria-hidden="true" />
        </span>

        <div className="flex-1">
          <h2 className="text-[clamp(24px,2.6vw,34px)] font-bold leading-tight tracking-[-0.025em]">
            Download DayBook Today
          </h2>
          <p className="mt-2 text-base text-day-muted md:text-lg">
            Take control of your finances, anytime, anywhere.
          </p>
        </div>

        <a
          href={downloadUrl}
          className="group inline-flex w-full items-center justify-center gap-3 rounded-2xl bg-day-ink px-7 py-4 text-white transition duration-300 hover:-translate-y-1 hover:bg-[#352a25] hover:shadow-[0_14px_30px_rgba(24,20,18,0.25)] md:w-auto"
        >
          <ArrowDownToLine
            className="size-7 transition-transform duration-300 group-hover:translate-y-0.5"
            aria-hidden="true"
          />
          <span className="flex flex-col text-left">
            <small className="text-xs text-white/75">Download the app</small>
            <strong className="text-lg leading-tight">For Android</strong>
          </span>
        </a>
      </div>
    </section>
  );
}