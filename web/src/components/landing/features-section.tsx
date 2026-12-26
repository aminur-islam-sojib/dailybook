import Image from "next/image";

export function FeaturesSection() {
  return (
    <section
      id="features"
      className="relative overflow-hidden lg:flex lg:min-h-[max(680px,min(46vw,900px))] lg:items-center"
    >
      <div className="relative z-10 mx-auto w-full max-w-[1280px] px-5 pt-16 sm:px-10 lg:py-16">
        <div className="lg:max-w-[40%]">
          <span className="inline-flex items-center gap-3 rounded-full bg-day-peach px-5 py-2.5 text-base font-medium text-day-orange">
            <span className="size-2.5 rounded-full bg-day-orange" aria-hidden="true" />
            Powerful Features
          </span>
          <h2 className="mb-6 mt-7 text-[clamp(40px,4.6vw,58px)] font-bold leading-[1.1] tracking-[-0.04em]">
            Everything you need in <span className="text-day-orange">one place.</span>
          </h2>
          <p className="max-w-[22em] text-xl leading-relaxed text-day-muted xl:text-2xl">
            A simple and beautiful way to manage your personal finances.
          </p>
          <span className="mt-9 block h-1.5 w-20 rounded-full bg-day-orange" aria-hidden="true" />
        </div>
      </div>

      {/* Full width below the text on mobile, pinned right on desktop */}
      <div className="relative mt-8 aspect-[1267/761] w-full lg:absolute lg:right-0 lg:top-1/2 lg:mt-0 lg:w-[60%] lg:-translate-y-1/2">
        <Image
          src="/daybook/phones-right.png"
          alt="DayBook statistics, expenses and lending screens"
          fill
          quality={90}
          sizes="(min-width: 1024px) 60vw, 100vw"
          className="object-contain object-right [mask-image:linear-gradient(to_bottom,transparent,black_12%,black_90%,transparent)]"
        />
      </div>
    </section>
  );
}