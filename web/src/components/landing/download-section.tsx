import { ArrowDownToLine, WalletCards } from "lucide-react";
import { downloadUrl } from "./constants";

export function DownloadSection() {
  return (
    <section className="download-card" id="download">
      <span className="download-logo" aria-hidden="true">
        <WalletCards />
      </span>
      <div className="download-copy">
        <h2>Download DayBook Today</h2>
        <p>Take control of your finances, anytime, anywhere.</p>
      </div>
      <a className="store-badge" href={downloadUrl}>
        <ArrowDownToLine aria-hidden="true" />
        <span>
          <small>DOWNLOAD THE APP</small>
          <strong>For Android</strong>
        </span>
      </a>
    </section>
  );
}
