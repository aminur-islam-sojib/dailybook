import Image from "next/image";

export function FeaturesSection() {
  return (
    <section className="relative mx-auto flex aspect-[1827/861] min-h-[355px] w-[calc(100%_-_96px)] max-w-[1120px] items-center overflow-hidden max-[760px]:min-h-[310px] max-[760px]:w-[min(calc(100%_-_48px),620px)] max-[600px]:min-h-0 max-[600px]:w-[calc(100%_-_40px)] max-[600px]:aspect-auto max-[600px]:flex-col max-[600px]:items-stretch max-[600px]:pt-[22px]" id="features">
      <div className="relative z-10 w-[40%] pl-[2.5%] max-[760px]:w-[43%] max-[600px]:w-full max-[600px]:p-0">
        <span className="inline-flex items-center gap-[9px] rounded-full bg-day-peach px-[13px] py-2 text-xs">
          <span className="size-2 rounded-full bg-day-orange" aria-hidden="true" />
          Powerful Features
        </span>
        <h2 className="mb-3 mt-4 text-[clamp(28px,3.8vw,40px)] font-bold leading-[1.16] tracking-[-0.045em] max-[600px]:text-[32px]">
          Everything you need
          <br />
          in <span className="text-day-orange">one place.</span>
        </h2>
        <p className="max-w-[21em] text-base leading-[1.55] text-day-muted max-[600px]:max-w-[28em]">
          A simple and beautiful way to manage your personal finances.
        </p>
        <span className="mt-5 block h-[3px] w-[42px] bg-day-orange" aria-hidden="true" />
      </div>
      <Image
        className="absolute inset-0 z-0 size-full object-cover object-center max-[600px]:relative max-[600px]:inset-auto max-[600px]:mx-[-20px] max-[600px]:mt-2.5 max-[600px]:h-auto max-[600px]:aspect-[4/3] max-[600px]:w-[calc(100%+40px)] max-[600px]:object-[right_center]"
        src="/daybook/showcase.webp"
        alt="DayBook statistics, expenses, and lending screens"
        width={1827}
        height={861}
      />
    </section>
  );
}
