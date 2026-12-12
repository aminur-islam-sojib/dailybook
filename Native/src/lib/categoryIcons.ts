/**
 * Choices for the category editor: a curated set of MaterialCommunityIcons
 * (with words to search by) and common emoji. Every icon name here is checked
 * against the icon font in the tests.
 */
export type IconChoice = {
  name: string;
  /** What TalkBack reads out; unique. */
  label: string;
  words: string;
};

export const ICON_CHOICES: IconChoice[] = [
  // Food & drink
  { name: 'silverware-fork-knife', label: 'Meal', words: 'food restaurant meal eat lunch dinner' },
  { name: 'food', label: 'Fast food', words: 'food burger fast food snack' },
  { name: 'coffee', label: 'Coffee', words: 'coffee tea cafe drink' },
  { name: 'cup', label: 'Drink', words: 'drink cup juice' },
  { name: 'cart', label: 'Groceries', words: 'grocery groceries market shopping cart bazar' },
  { name: 'fish', label: 'Fish', words: 'fish market seafood' },
  { name: 'food-apple', label: 'Fruit', words: 'fruit apple vegetables healthy' },
  { name: 'cake-variant', label: 'Cake', words: 'cake sweets dessert birthday' },
  // Transport
  { name: 'bus', label: 'Bus', words: 'bus transport travel commute' },
  { name: 'car', label: 'Car', words: 'car taxi uber ride' },
  { name: 'motorbike', label: 'Motorbike', words: 'motorbike bike pathao ride' },
  { name: 'rickshaw', label: 'Rickshaw', words: 'rickshaw cng auto transport' },
  { name: 'train', label: 'Train', words: 'train rail metro' },
  { name: 'airplane', label: 'Flight', words: 'flight airplane travel trip' },
  { name: 'gas-station', label: 'Fuel', words: 'fuel petrol gas octane' },
  { name: 'parking', label: 'Parking', words: 'parking toll' },
  // Home & bills
  { name: 'home', label: 'Home', words: 'home rent house' },
  { name: 'receipt', label: 'Receipt', words: 'bills receipt invoice' },
  { name: 'flash', label: 'Electricity', words: 'electricity power bill' },
  { name: 'water', label: 'Water', words: 'water bill' },
  { name: 'fire', label: 'Cooking gas', words: 'gas cooking stove bill' },
  { name: 'wifi', label: 'Internet', words: 'internet wifi broadband' },
  { name: 'cellphone', label: 'Mobile phone', words: 'mobile phone recharge' },
  { name: 'television', label: 'TV', words: 'tv cable dish' },
  { name: 'tools', label: 'Repairs', words: 'repair maintenance tools' },
  { name: 'broom', label: 'Cleaning', words: 'cleaning maid helper' },
  // Shopping & personal
  { name: 'shopping', label: 'Shopping bag', words: 'shopping bag clothes' },
  { name: 'tshirt-crew', label: 'Clothes', words: 'clothes clothing fashion' },
  { name: 'shoe-sneaker', label: 'Shoes', words: 'shoes' },
  { name: 'lipstick', label: 'Beauty', words: 'beauty cosmetics makeup' },
  { name: 'content-cut', label: 'Haircut', words: 'haircut salon barber' },
  { name: 'laptop', label: 'Laptop', words: 'laptop computer gadget electronics office' },
  { name: 'gift', label: 'Gift', words: 'gift present' },
  // Health & family
  { name: 'medical-bag', label: 'Medical', words: 'health medical hospital doctor' },
  { name: 'pill', label: 'Medicine', words: 'medicine pharmacy pills' },
  { name: 'tooth', label: 'Dentist', words: 'dentist teeth' },
  { name: 'dumbbell', label: 'Gym', words: 'gym fitness sport' },
  { name: 'account-group', label: 'Family', words: 'family people relatives' },
  { name: 'baby-carriage', label: 'Baby', words: 'baby kids child' },
  { name: 'paw', label: 'Pet', words: 'pet dog cat' },
  { name: 'hand-heart', label: 'Charity', words: 'charity donation zakat sadaqah' },
  { name: 'mosque', label: 'Mosque', words: 'mosque religion prayer' },
  // Learning & fun
  { name: 'school', label: 'School', words: 'education school tuition' },
  { name: 'book-open-variant', label: 'Books', words: 'books reading study' },
  { name: 'movie-open', label: 'Movies', words: 'movie cinema fun entertainment' },
  { name: 'gamepad-variant', label: 'Games', words: 'games gaming' },
  { name: 'music', label: 'Music', words: 'music concert' },
  { name: 'beach', label: 'Holiday', words: 'holiday vacation trip tour' },
  { name: 'party-popper', label: 'Party', words: 'party celebration event' },
  // Money & work
  { name: 'cash', label: 'Cash', words: 'cash salary money' },
  { name: 'cash-multiple', label: 'Money', words: 'money income cash' },
  { name: 'bank', label: 'Bank', words: 'bank fees charges' },
  { name: 'credit-card', label: 'Card', words: 'card credit emi installment' },
  { name: 'piggy-bank', label: 'Savings', words: 'savings piggy bank deposit' },
  { name: 'chart-line', label: 'Investment', words: 'investment stocks profit' },
  { name: 'briefcase', label: 'Work', words: 'work job business office' },
  { name: 'storefront', label: 'Shop', words: 'business shop store sales' },
  { name: 'handshake', label: 'Deal', words: 'deal commission business' },
  { name: 'percent', label: 'Percent', words: 'interest tax discount' },
  { name: 'shield-check', label: 'Insurance', words: 'insurance' },
  { name: 'hand-coin', label: 'Loan', words: 'loan lend borrow' },
  { name: 'dots-horizontal-circle', label: 'Other', words: 'other misc' },
  { name: 'tag', label: 'Tag', words: 'tag label other' },
];

export const EMOJI_CHOICES = [
  '🍔', '🍕', '🍜', '🍛', '🥘', '☕', '🍵', '🧃', '🍎', '🥦', '🐟', '🍰',
  '🛒', '🛍️', '👕', '👟', '💄', '💇', '🎁', '💍',
  '🚌', '🚕', '🏍️', '🛺', '🚆', '✈️', '⛽', '🅿️',
  '🏠', '💡', '💧', '🔥', '📶', '📱', '📺', '🔧', '🧹',
  '💊', '🏥', '🦷', '🏋️', '👨‍👩‍👧', '👶', '🐶', '🐱', '🤲', '🕌',
  '🎓', '📚', '🎬', '🎮', '🎵', '🏖️', '🎉', '⚽',
  '💰', '💵', '🏦', '💳', '🐷', '📈', '💼', '🏪', '🤝', '🧾', '📦', '⭐',
];

/** Lower-case words for the icon search; empty query shows everything. */
export function searchIcons(query: string): IconChoice[] {
  const q = query.trim().toLowerCase();
  if (!q) return ICON_CHOICES;
  return ICON_CHOICES.filter((i) => i.words.includes(q) || i.name.includes(q) || i.label.toLowerCase().includes(q));
}

/**
 * The first emoji in what the user typed or pasted, kept whole (family,
 * skin tone and flag emoji are several code points). Null if there's none.
 */
export function firstEmoji(text: string): string | null {
  const trimmed = text.trim();
  if (!trimmed) return null;
  const Segmenter = (Intl as { Segmenter?: typeof Intl.Segmenter }).Segmenter;
  const first = Segmenter
    ? new Segmenter(undefined, { granularity: 'grapheme' }).segment(trimmed)[Symbol.iterator]().next().value?.segment
    : Array.from(trimmed)[0];
  if (!first) return null;
  return /\p{Extended_Pictographic}|\p{Regional_Indicator}/u.test(first) ? first : null;
}

export const CATEGORY_NAME_MAX = 30;

/**
 * Returns an error message, or null if the name is fine. `previous` is the
 * name already saved: an imported name may be longer than we allow for new
 * ones, and it can stay as it is.
 */
export function categoryNameProblem(name: string, previous?: string): string | null {
  const n = name.trim();
  if (!n) return 'Give the category a name.';
  if (n.length > CATEGORY_NAME_MAX && n !== previous?.trim()) return `Keep the name under ${CATEGORY_NAME_MAX} characters.`;
  return null;
}

/**
 * How two category names are compared: spaces at the ends and letter case
 * don't count, for any alphabet ("Éducation" = "éducation"). SQLite's lower()
 * only knows A-Z, so we compare in JavaScript. The editor and the importer
 * both use this.
 */
export function nameKey(name: string): string {
  return name.trim().toLowerCase();
}
