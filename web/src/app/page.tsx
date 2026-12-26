import { BenefitsSection } from "@/components/landing/benefits-section";
import { DownloadSection } from "@/components/landing/download-section";
import { FAQSection } from "@/components/landing/faq-section";
import { FeaturesSection } from "@/components/landing/features-section";
import { Footer } from "@/components/landing/footer";
import { HeroSection } from "@/components/landing/hero-section";
import { SiteHeader } from "@/components/landing/site-header";

export default function Home() {
  return (
    <>
      <div className="site-top" id="top">
        <SiteHeader />
        <HeroSection />
      </div>
      <BenefitsSection />
      <FeaturesSection />
      <div className="wrap lower-content">
        <DownloadSection />
        <FAQSection />
        <Footer />
      </div>
    </>
  );
}
