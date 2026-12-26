import Image from "next/image";
import { ArrowDownToLine } from "lucide-react";
import { downloadUrl } from "./constants";

export function HeroSection() {
  return (
    <main
      id="about"
      className="relative isolate flex min-h-svh flex-col overflow-hidden bg-gradient-to-b from-[#fff5ec] to-[#fde3cd] lg:justify-center"
    >
      <div className="relative z-10 mx-auto w-full max-w-[1200px] px-5 pt-28 sm:px-10 lg:pt-[88px]">
        <div className="max-w-[520px]">
          <span className="inline-flex items-center gap-2.5 rounded-full bg-day-peach px-4 py-2 text-sm">
            <span className="size-2.5 rounded-full bg-day-orange" aria-hidden="true" />
            Personal Finance App
          </span>

          <h1 className="my-6 text-[clamp(44px,12vw,64px)] font-bold leading-[1.04] tracking-[-0.045em] lg:text-[clamp(48px,min(6vw,10vh),76px)]">
            Your money.
            <br />
            Your day.
            <br />
            <span className="text-day-orange-text">Your control.</span>
          </h1>

          <p className="mb-8 max-w-[28em] text-lg leading-relaxed text-day-muted">
            Track expenses, manage income, and take control of your finances, effortlessly.
          </p>

          <a
            href={downloadUrl}
            className="inline-flex items-center gap-3 rounded-full bg-day-ink px-8 py-4 font-semibold text-white transition hover:-translate-y-px hover:bg-[#352a25]"
          >
            <ArrowDownToLine className="size-5" aria-hidden="true" />
            Download DayBook
          </a>
        </div>
      </div>

      {/* Below the text on mobile, pinned to the right on desktop */}
      <div className="relative mt-8 min-h-[440px] w-full flex-1 [mask-image:linear-gradient(to_bottom,transparent,black_64px)] lg:absolute lg:bottom-0 lg:right-[min(0px,calc((100vw_-_1440px)*0.2))] lg:top-[88px] lg:-z-10 lg:mt-0 lg:min-h-0 lg:w-auto lg:aspect-[1672/941]">
        <picture className="absolute inset-0">
          <source
            media="(min-width: 1024px)"
            srcSet="/daybook/hero1.webp"
          />
          <Image
            src="/daybook/hero.webp"
            alt="DayBook expense tracker on a smartphone"
            fill
            loading="eager"
            fetchPriority="high"
            sizes="100vw"
            className="object-cover object-[85%_bottom] lg:[mask-image:linear-gradient(to_right,transparent,black_20%)]"
          />
        </picture>
      </div>
    </main>
  );
}