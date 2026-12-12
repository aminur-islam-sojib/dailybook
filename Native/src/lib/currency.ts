/**
 * Currencies the app knows about. Amounts are always stored as whole numbers
 * in the currency's smallest unit ("minor units"), e.g. paisa for BDT.
 */
export type Currency = {
  code: string;
  symbol: string;
  name: string;
  /** Digits after the decimal point. 2 for BDT/USD, 0 for JPY/KRW. */
  decimals: number;
};

const LIST: Currency[] = [
  { code: 'BDT', symbol: '৳', name: 'Bangladeshi Taka', decimals: 2 },
  { code: 'USD', symbol: '$', name: 'US Dollar', decimals: 2 },
  { code: 'EUR', symbol: '€', name: 'Euro', decimals: 2 },
  { code: 'GBP', symbol: '£', name: 'British Pound', decimals: 2 },
  { code: 'INR', symbol: '₹', name: 'Indian Rupee', decimals: 2 },
  { code: 'PKR', symbol: 'Rs', name: 'Pakistani Rupee', decimals: 2 },
  { code: 'NPR', symbol: 'Rs', name: 'Nepalese Rupee', decimals: 2 },
  { code: 'LKR', symbol: 'Rs', name: 'Sri Lankan Rupee', decimals: 2 },
  { code: 'SAR', symbol: 'SAR', name: 'Saudi Riyal', decimals: 2 },
  { code: 'AED', symbol: 'AED', name: 'UAE Dirham', decimals: 2 },
  { code: 'QAR', symbol: 'QAR', name: 'Qatari Riyal', decimals: 2 },
  { code: 'KWD', symbol: 'KWD', name: 'Kuwaiti Dinar', decimals: 3 },
  { code: 'OMR', symbol: 'OMR', name: 'Omani Rial', decimals: 3 },
  { code: 'MYR', symbol: 'RM', name: 'Malaysian Ringgit', decimals: 2 },
  { code: 'SGD', symbol: 'S$', name: 'Singapore Dollar', decimals: 2 },
  { code: 'THB', symbol: '฿', name: 'Thai Baht', decimals: 2 },
  { code: 'CNY', symbol: 'CN¥', name: 'Chinese Yuan', decimals: 2 },
  { code: 'JPY', symbol: '¥', name: 'Japanese Yen', decimals: 0 },
  { code: 'KRW', symbol: '₩', name: 'South Korean Won', decimals: 0 },
  { code: 'CAD', symbol: 'CA$', name: 'Canadian Dollar', decimals: 2 },
  { code: 'AUD', symbol: 'A$', name: 'Australian Dollar', decimals: 2 },
];

const BY_CODE = new Map(LIST.map((c) => [c.code, c]));

export const DEFAULT_CURRENCY = 'BDT';
export const currencies: readonly Currency[] = LIST;

/** Unknown codes fall back to a 2-decimal currency showing the code itself. */
export function getCurrency(code: string): Currency {
  return BY_CODE.get(code) ?? { code, symbol: code, name: code, decimals: 2 };
}
