import { Logo } from "./logo";

export function Footer() {
  return (
    <footer className="footer">
      <Logo />
      <nav className="footer-nav" aria-label="Footer navigation">
        <a href="#features">Features</a>
        <a href="#about">About</a>
        <a href="#faq">FAQ</a>
      </nav>
      <span className="tagline">Plan Better. Live Smarter.</span>
    </footer>
  );
}
