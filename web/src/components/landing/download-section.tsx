import { ArrowDownToLine, WalletCards } from "lucide-react";
import { downloadUrl } from "./constants";

export function DownloadSection() {
  return (
    <section className="flex min-h-[100px] items-center gap-[18px] rounded-[26px] bg-day-peach px-7 py-4 max-[600px]:flex-wrap max-[600px]:gap-3 max-[600px]:rounded-[22px] max-[600px]:p-[18px]" id="download">
      <span className="grid size-[58px] flex-none place-items-center rounded-2xl bg-day-orange text-white max-[600px]:size-12" aria-hidden="true">
        <WalletCards className="size-[34px] stroke-[2.2] max-[600px]:size-[29px]" />
      </span>
      <div className="flex-1 max-[600px]:min-w-[calc(100%-64px)]">
        <h2 className="mb-[5px] text-base font-semibold tracking-[-0.025em] max-[600px]:text-[15px]">Download DayBook Today</h2>
        <p className="m-0 text-xs text-day-muted">Take control of your finances, anytime, anywhere.</p>
      </div>
      <a className="inline-flex min-w-[164px] items-center justify-center gap-[9px] rounded-[10px] border border-[#393633] bg-day-ink px-[13px] py-[9px] text-white transition-colors duration-150 hover:bg-[#352a25] max-[600px]:ml-[60px] max-[600px]:min-h-[46px]" href={downloadUrl}>
        <ArrowDownToLine className="size-[22px]" aria-hidden="true" />
        <span className="flex flex-col text-left">
          <small className="text-[8px] leading-[1.2]">DOWNLOAD THE APP</small>
          <strong className="text-sm leading-[1.2]">For Android</strong>
        </span>
      </a>
    </section>
  );
}
