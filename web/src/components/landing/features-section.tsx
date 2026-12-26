import Image from "next/image";

export function FeaturesSection() {
  return (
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
  );
}
