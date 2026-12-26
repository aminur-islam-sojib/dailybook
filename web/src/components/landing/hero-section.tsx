import Image from "next/image";
import { ArrowDownToLine } from "lucide-react";
import { downloadUrl } from "./constants";

export function HeroSection() {
  return (
    <main className="wrap hero" id="about">
      <div className="hero-copy">
        <span className="eyebrow">Personal Finance App</span>
        <h1>
          Your money.
          <br />
          Your day.
          <br />
          <span className="accent">Your control.</span>
        </h1>
        <p className="lead">
          Track expenses, manage income, and take control of your finances —
          effortlessly.
        </p>
        <a className="button hero-button" href={downloadUrl}>
          <ArrowDownToLine aria-hidden="true" />
          Download DayBook
        </a>
      </div>
      <Image
        className="hero-art"
        src="/daybook/hero.webp"
        alt="DayBook expense tracker displayed on a smartphone"
        width={1672}
        height={941}
        priority
      />
    </main>
  );
}
