import Image from "next/image";
import {
  ArrowDownToLine,
  ArrowRight,
  Bell,
  ChartNoAxesColumnIncreasing,
  Handshake,
  WalletCards,
} from "lucide-react";

const downloadUrl =
  "https://github.com/aminur-islam-sojib/dailybook/releases/download/v1.0.0/DailyBook-v1.0.0.apk";

function Logo() {
  return (
    <a className="logo" href="#top" aria-label="DayBook home">
      <span className="logo-mark" aria-hidden="true">
        <WalletCards />
      </span>
      <span>
        Day<span className="accent">Book</span>
      </span>
    </a>
  );
}

const benefits = [
  {
    Icon: ChartNoAxesColumnIncreasing,
    text: (
      <>
        Monthly
        <br />
        Insights
      </>
    ),
  },
  {
    Icon: WalletCards,
    text: (
      <>
        Track Expenses
        <br />
        &amp; Income
      </>
    ),
  },
  {
    Icon: Handshake,
    text: (
      <>
        Manage Loans
        <br />
        with Ease
      </>
    ),
  },
  {
    Icon: Bell,
    text: (
      <>
        Never Miss
        <br />
        a Payment
      </>
    ),
  },
];

export default function Home() {
  return (
    <>
      <div className="site-top" id="top">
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
      </div>

      <section className="wrap benefits" aria-label="DayBook benefits">
        {benefits.map(({ Icon, text }, index) => (
          <div className="benefit" key={index}>
            <span className="benefit-icon" aria-hidden="true">
              <Icon />
            </span>
            <span>{text}</span>
          </div>
        ))}
      </section>

      <section className="wrap features" id="features">
        <div className="features-copy">
          <span className="eyebrow">Powerful Features</span>
          <h2>
            Everything you need
            <br />
            in <span className="accent">one place.</span>
          </h2>
          <p className="lead">
            A simple and beautiful way to manage your personal finances.
          </p>
        </div>
        <Image
          className="showcase-art"
          src="/daybook/showcase.webp"
          alt="DayBook statistics, expenses, and lending screens"
          width={1827}
          height={861}
        />
      </section>

      <div className="wrap lower-content">
        <section className="download-card" id="download">
          <span className="download-logo" aria-hidden="true">
            <WalletCards />
          </span>
          <div className="download-copy">
            <h2>Download DayBook Today</h2>
            <p>Take control of your finances, anytime, anywhere.</p>
          </div>
          <a className="store-badge" href={downloadUrl}>
            <ArrowDownToLine aria-hidden="true" />
            <span>
              <small>DOWNLOAD THE APP</small>
              <strong>For Android</strong>
            </span>
          </a>
        </section>

        <section className="faq" id="faq" aria-label="Frequently asked question">
          <details>
            <summary>How do I install DayBook?</summary>
            <p>
              Open the downloaded APK, allow installs from your browser if
              prompted, then tap Install.
            </p>
          </details>
        </section>

        <footer className="footer">
          <Logo />
          <nav className="footer-nav" aria-label="Footer navigation">
            <a href="#features">Features</a>
            <a href="#about">About</a>
            <a href="#faq">FAQ</a>
          </nav>
          <span className="tagline">Plan Better. Live Smarter.</span>
        </footer>
      </div>
    </>
  );
}
