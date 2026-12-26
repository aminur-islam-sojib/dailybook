export function FAQSection() {
  return (
    <section className="pt-5" id="faq" aria-label="Frequently asked question">
      <details className="border-b border-day-line px-0.5 py-3 text-[13px]">
        <summary className="cursor-pointer font-semibold">How do I install DayBook?</summary>
        <p className="mb-0 mt-2.5 leading-[1.5] text-day-muted">
          Open the downloaded APK, allow installs from your browser if prompted,
          then tap Install.
        </p>
      </details>
    </section>
  );
}
