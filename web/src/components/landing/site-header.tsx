import { ArrowRight } from "lucide-react";
import { Logo } from "./logo";

const links = [
  { href: "#about", label: "About" },
  { href: "#features", label: "Features" },
  { href: "#faq", label: "FAQ" },
];

export function SiteHeader() {
  return (
    <header className="fixed inset-x-0 top-0 z-[1000] bg-[#fff5ec]/80 backdrop-blur-md">
      <div className="mx-auto flex min-h-[78px] w-[calc(100%_-_96px)] max-w-[1120px] items-center justify-between gap-5 max-[760px]:w-[min(calc(100%_-_48px),620px)] max-[600px]:min-h-[68px] max-[600px]:w-[calc(100%_-_40px)]">
        <Logo />
        <nav className="flex items-center gap-[34px] text-sm max-[760px]:gap-4" aria-label="Main navigation">
          {links.map(({ href, label }) => (
            <a key={href} href={href} className="transition-colors hover:text-day-orange-text max-[760px]:hidden">
              {label}
            </a>
          ))}
          <a
            href="#download"
            className="inline-flex items-center gap-2 rounded-full bg-day-ink px-[17px] py-3 text-xs font-semibold text-white transition hover:-translate-y-px hover:bg-[#352a25] max-[600px]:px-[13px] max-[600px]:py-2.5"
          >
            Download App <ArrowRight className="size-[15px]" aria-hidden="true" />
          </a>
        </nav>
      </div>
    </header>
  );
}