import { BenefitsSection } from "@/components/landing/benefits-section";
import { DownloadSection } from "@/components/landing/download-section";
import { FaqSection } from "@/components/landing/FaqSection";
import { FeaturesSection } from "@/components/landing/features-section";
import { Footer } from "@/components/landing/footer";
import { HeroSection } from "@/components/landing/hero-section";
import { SiteHeader } from "@/components/landing/site-header";

export default function Home() {
  return (
    <>
      <div
        className="relative isolate bg-[linear-gradient(115deg,#fffaf6_45%,#ffeede)] before:absolute before:inset-x-0 before:top-[78px] before:bottom-0 before:z-0 before:bg-[url('/daybook/hero.webp')] before:bg-cover before:bg-right-bottom before:bg-no-repeat before:content-[''] min-[1101px]:min-h-[550px] max-[600px]:before:hidden"
        id="top"
      >
        <SiteHeader />
        <HeroSection />
      </div>
      <BenefitsSection />
      <FeaturesSection />

      <div className="mx-auto w-[calc(100%_-_96px)] max-w-[1280px]  max-[760px]:w-[min(calc(100%_-_48px),620px)] max-[600px]:w-[calc(100%_-_40px)] max-[600px]:pt-2.5">
        <DownloadSection />
      </div>
      <FaqSection />
      <div className="mx-auto w-full max-w-[1120px] px-5 sm:px-10">
        <Footer />
      </div>
    </>
  );
}
