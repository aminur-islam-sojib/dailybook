import type { Metadata, Viewport } from "next";
import { Inter } from "next/font/google";
import "./globals.css";
import { cn } from "@/lib/utils";

const inter = Inter({
  variable: "--font-sans",
  subsets: ["latin"],
});

const siteUrl = "https://daybook.sojibahmed.xyz";
const title = "DayBook — Personal Finance, Made Simple";
const description =
  "Take control of your money with DayBook. Track expenses, manage income, and stay on top of loans and payments—all in one simple app.";
const socialImage = "/DayBook%20Finance%20App%20Poster.png";

export const metadata: Metadata = {
  metadataBase: new URL(siteUrl),
  title,
  description,
  applicationName: "DayBook",
  icons: {
    icon: {
      url: "/DayBook%20Rounded%20Logo.svg",
      type: "image/svg+xml",
    },
  },
  alternates: {
    canonical: "/",
  },
  keywords: [
    "DayBook",
    "personal finance app",
    "expense tracker",
    "income tracker",
    "money management",
  ],
  openGraph: {
    type: "website",
    locale: "en_US",
    url: "/",
    siteName: "DayBook",
    title,
    description,
    images: [
      {
        url: socialImage,
        width: 1122,
        height: 1402,
        alt: "DayBook personal finance app poster",
      },
    ],
  },
  twitter: {
    card: "summary_large_image",
    title,
    description,
    images: [socialImage],
  },
};

export const viewport: Viewport = {
  colorScheme: "light",
  themeColor: "#fff7f0",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html
      lang="en"
      className={cn("h-full", "antialiased", "font-sans", inter.variable)}
    >
      <body className="min-h-full flex flex-col">{children}</body>
    </html>
  );
}
