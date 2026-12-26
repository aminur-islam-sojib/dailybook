import Image from "next/image";
import { ChevronDown } from "lucide-react";

const faqs = [
  {
    q: "Is DayBook free to use?",
    a: "Yes, DayBook is free to download and use.",
  },
  {
    q: "Can I track both income and expenses?",
    a: "Yes. Add income and expense entries, organize them by category and add notes.",
  },
  {
    q: "Is my data safe and private?",
    a: "Your entries are stored on your own device. You can back them up and restore them when you need to.",
  },
  {
    q: "Can I add multiple accounts?",
    a: "Yes. You can add cards, bank accounts and mobile wallets such as bKash and Nagad.",
  },
  {
    q: "How do I get started?",
    a: "Download the APK, open it on your Android phone, allow installation if asked, then tap Install.",
  },
];

export function FaqSection() {
  return (
    <section id="faq" className="bg-gradient-to-b from-[#fff1e6] to-[#fff7f0] px-5 py-20 sm:px-10">
      <div className="mx-auto max-w-[1120px]">
        <div className="reveal text-center">
          <span className="inline-flex items-center gap-2.5 rounded-full bg-day-peach px-5 py-2.5">
            <span className="size-2.5 animate-pulse rounded-full bg-day-orange motion-reduce:animate-none" aria-hidden="true" />
            FAQ
          </span>
          <h2 className="mt-5 text-[clamp(32px,4vw,48px)] font-bold leading-tight tracking-[-0.035em]">
            Frequently Asked <span className="text-day-orange-text">Questions</span>
          </h2>
          <p className="mt-3 text-lg text-day-muted sm:text-xl">
            Find quick answers to common questions about DayBook.
          </p>
        </div>

        <div className="mt-15 grid items-center gap-8 lg:grid-cols-[2fr_3fr]">
          <Image
            src="/daybook/animated_faq.svg"
            alt=""
            width={600}
            height={600}
            unoptimized
            className="reveal mx-auto h-auto w-full max-w-[480px]"
          />

          <div className="space-y-4">
            {faqs.map(({ q, a }) => (
              <details
                key={q}
                name="faq"
                className="faq-item reveal group rounded-3xl bg-white/70 shadow-[0_8px_30px_rgba(150,70,0,0.06)] transition-[translate,box-shadow,background-color] duration-300 open:bg-white hover:-translate-y-1 hover:bg-white hover:shadow-[0_14px_36px_rgba(150,70,0,0.12)]"
              >
                <summary className="flex cursor-pointer list-none items-center justify-between gap-4 rounded-3xl px-7 py-6 text-lg font-semibold [&::-webkit-details-marker]:hidden">
                  {q}
                  <ChevronDown
                    className="size-6 shrink-0 text-day-orange transition-transform duration-300 group-open:rotate-180"
                    aria-hidden="true"
                  />
                </summary>
                <p className="px-7 pb-6 leading-relaxed text-day-muted">{a}</p>
              </details>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}