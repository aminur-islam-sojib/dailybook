import { ArrowUpRight } from "lucide-react";
import { Logo } from "./logo";

export function Footer() {
  return (
    <footer className="mt-[18px] flex min-h-[74px] items-center justify-between gap-5 border-t border-day-line text-xs text-day-muted max-[760px]:flex-wrap max-[760px]:gap-3 max-[760px]:py-[18px]">
      <span className="[&_a]:text-base [&_.logo-mark]:size-[30px] [&_.logo-mark]:rounded-[9px] [&_.logo-mark_svg]:size-[19px]">
        <Logo />
      </span>
      <nav className="flex items-center gap-6 text-xs max-[760px]:order-1 max-[760px]:w-full max-[760px]:justify-center" aria-label="Footer navigation">
        <a className="transition-colors duration-150 hover:text-day-orange-text" href="#features">Features</a>
        <a className="transition-colors duration-150 hover:text-day-orange-text" href="#about">About</a>
        <a className="transition-colors duration-150 hover:text-day-orange-text" href="#faq">FAQ</a>
      </nav>
      <nav className="flex items-center gap-5 max-[760px]:order-2 max-[760px]:w-full max-[760px]:justify-center" aria-label="Personal links">
        <a
          className="inline-flex items-center gap-1.5 transition-colors duration-150 hover:text-day-orange-text"
          href="https://www.sojibahmed.xyz/"
          target="_blank"
          rel="noopener noreferrer"
        >
          Portfolio <ArrowUpRight className="size-3.5" aria-hidden="true" />
        </a>
        <a
          className="inline-flex items-center gap-1.5 transition-colors duration-150 hover:text-day-orange-text"
          href="https://github.com/aminur-islam-sojib"
          target="_blank"
          rel="noopener noreferrer"
        >
          GitHub
          <ArrowUpRight className="size-3.5" aria-hidden="true" />
        </a>
      </nav>
      <span className="ml-auto max-[760px]:ml-auto">Plan Better. Live Smarter.</span>
    </footer>
  );
}
