import {
  Bell,
  ChartNoAxesColumnIncreasing,
  Handshake,
  WalletCards,
} from "lucide-react";

const benefits = [
  {
    Icon: ChartNoAxesColumnIncreasing,
    label: "Monthly Insights",
    firstLine: "Monthly",
    secondLine: "Insights",
  },
  {
    Icon: WalletCards,
    label: "Track Expenses and Income",
    firstLine: "Track Expenses",
    secondLine: "& Income",
  },
  {
    Icon: Handshake,
    label: "Manage Loans with Ease",
    firstLine: "Manage Loans",
    secondLine: "with Ease",
  },
  {
    Icon: Bell,
    label: "Never Miss a Payment",
    firstLine: "Never Miss",
    secondLine: "a Payment",
  },
];

export function BenefitsSection() {
  return (
    <section className="mx-auto grid w-[calc(100%_-_96px)] max-w-[1120px] grid-cols-4 pb-[46px] pt-5 text-center max-[760px]:w-[min(calc(100%_-_48px),620px)] max-[760px]:pb-[30px] max-[600px]:w-[calc(100%_-_40px)] max-[600px]:grid-cols-2 max-[600px]:gap-y-[14px] max-[600px]:pt-2.5" aria-label="DayBook benefits">
      {benefits.map(({ Icon, label, firstLine, secondLine }) => (
        <div className="flex min-h-[94px] flex-col items-center justify-center gap-2 border-l border-day-line text-sm leading-[1.3] first:border-l-0 max-[600px]:min-h-[105px] max-[600px]:text-[13px] max-[600px]:odd:border-l-0" key={label}>
          <span className="grid size-[54px] place-items-center rounded-[18px] bg-day-peach text-day-orange" aria-hidden="true">
            <Icon className="size-[27px] stroke-[2.2]" />
          </span>
          <span>
            {firstLine}
            <br />
            {secondLine}
          </span>
        </div>
      ))}
    </section>
  );
}
