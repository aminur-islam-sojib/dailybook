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
    <section className="wrap benefits" aria-label="DayBook benefits">
      {benefits.map(({ Icon, label, firstLine, secondLine }) => (
        <div className="benefit" key={label}>
          <span className="benefit-icon" aria-hidden="true">
            <Icon />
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
