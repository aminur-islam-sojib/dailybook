import type { CoinPieBackup } from '../coinpie';

/** A small backup shaped like a real CoinPie v2 export (made-up data). */
export function sampleBackup(): CoinPieBackup {
  return {
    app: 'CoinPie',
    version: 2,
    exportedAt: 1796870387810,
    categories: [
      { id: 1, name: 'Food', type: 'EXPENSE', icon: 'restaurant', emoji: false, color: 4294924831, position: 1 },
      { id: 2, name: 'Transport', type: 'EXPENSE', icon: 'bus', emoji: false, color: 4281303277, position: 2 },
      { id: 11, name: 'Salary', type: 'INCOME', icon: 'payments', emoji: false, color: 4280263546, position: 1 },
      { id: 18, name: 'Loan', type: 'EXPENSE', icon: 'money', emoji: false, color: 4279203438, position: 3 },
      { id: 19, name: 'Gift', type: 'EXPENSE', icon: 'money', emoji: false, color: 4293216333, position: 4 },
      { id: 20, name: 'Gift', type: 'INCOME', icon: 'gift', emoji: false, color: 4293216333, position: 2 },
      { id: 21, name: 'Coffee', type: 'EXPENSE', icon: '☕', emoji: true, color: 4294924831, position: 5 },
      { id: 22, name: 'Mystery', type: 'EXPENSE', icon: 'unknown-icon', emoji: false, color: 4294924831, position: 6 },
    ],
    entries: [
      { id: 1, amount: 2200000, categoryId: 11, epochDay: 20795, createdAt: 100 },
      { id: 2, amount: 12000, categoryId: 1, epochDay: 20795, createdAt: 101, note: ' Lunch ' },
      { id: 3, amount: 1000, categoryId: 2, epochDay: 20794, createdAt: 102, note: '' },
      { id: 4, amount: 200000, categoryId: 18, epochDay: 20759, createdAt: 103 },
      { id: 5, amount: 500, categoryId: 21, epochDay: 20796, createdAt: 104 },
    ],
    people: [
      { id: 1, name: 'Rony', phone: '', createdAt: 10 },
      { id: 2, name: 'rony ', phone: '', createdAt: 20 },
      { id: 3, name: 'Nafis', phone: '017', createdAt: 30 },
    ],
    loanEntries: [
      { id: 1, personId: 1, dir: 'GAVE', amount: 100000, epochDay: 20766, createdAt: 11 },
      { id: 2, personId: 2, dir: 'GAVE', amount: 200000, epochDay: 20768, createdAt: 21 },
      { id: 4, personId: 1, dir: 'GOT', amount: 50000, epochDay: 20792, createdAt: 12 },
      { id: 5, personId: 3, dir: 'GAVE', amount: 6000, epochDay: 20797, createdAt: 31 },
    ],
  };
}
