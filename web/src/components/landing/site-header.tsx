import { ArrowRight } from "lucide-react";
import { Logo } from "./logo";

export function SiteHeader() {
  return (
    <header className="wrap header">
      <Logo />
      <nav className="nav" aria-label="Main navigation">
        <a href="#features">Features</a>
        <a href="#about">About</a>
        <a href="#faq">FAQ</a>
        <a className="button header-button" href="#download">
          Download App <ArrowRight aria-hidden="true" />
        </a>
      </nav>
    </header>
  );
}
