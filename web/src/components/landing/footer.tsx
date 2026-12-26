import { Logo } from "./logo";

export function Footer() {
  return (
    <footer className="mt-[18px] flex min-h-[74px] items-center justify-between gap-5 border-t border-day-line text-xs text-day-muted max-[600px]:flex-wrap max-[600px]:gap-3 max-[600px]:py-[18px]">
      <span className="[&_a]:text-base [&_.logo-mark]:size-[30px] [&_.logo-mark]:rounded-[9px] [&_.logo-mark_svg]:size-[19px]">
        <Logo />
      </span>
      <nav className="flex items-center gap-6 text-xs max-[600px]:order-1 max-[600px]:w-full max-[600px]:justify-center" aria-label="Footer navigation">
        <a className="transition-colors duration-150 hover:text-day-orange-text" href="#features">Features</a>
        <a className="transition-colors duration-150 hover:text-day-orange-text" href="#about">About</a>
        <a className="transition-colors duration-150 hover:text-day-orange-text" href="#faq">FAQ</a>
      </nav>
      <span className="tagline">Plan Better. Live Smarter.</span>
    </footer>
  );
}
