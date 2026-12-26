import {
  Bell,
  ChartNoAxesColumnIncreasing,
  Handshake,
  WalletCards,
} from "lucide-react";

const benefits = [
  { Icon: ChartNoAxesColumnIncreasing, lines: ["Monthly", "Insights"] },
  { Icon: WalletCards, lines: ["Track Expenses", "& Income"] },
  { Icon: Handshake, lines: ["Manage Loans", "with Ease"] },
  { Icon: Bell, lines: ["Never Miss", "a Payment"] },
];

export function BenefitsSection() {
  return (
    <section
      aria-label="DayBook benefits"
      className="relative z-20 -mt-10 rounded-t-[50%_40px] bg-[#fff7f0] pt-25 pb-0"
    >
      <ul className="mx-auto grid max-w-[1120px] grid-cols-2 gap-y-8 px-5 text-center lg:grid-cols-4">
        {benefits.map(({ Icon, lines }) => (
          <li
            key={lines.join(" ")}
            className="flex flex-col items-center gap-4 border-[#eadbd0] px-3 even:border-l lg:border-l lg:first:border-l-0"
          >
            <span className="grid size-[68px] place-items-center rounded-[20px] bg-day-peach text-day-orange">
              <Icon className="size-9 stroke-[2.2]" aria-hidden="true" />
            </span>
            <p className="text-[15px] font-medium leading-snug sm:text-lg">
              {lines[0]}
              <br />
              {lines[1]}
            </p>
          </li>
        ))}
      </ul>
    </section>
  );
}