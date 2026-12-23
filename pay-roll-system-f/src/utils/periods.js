const toPeriod = (date) => `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`;

/** Pay period of today, e.g. "2026-10". */
export const currentPeriod = () => toPeriod(new Date());

/** Selectable pay periods, newest first: next month, this month, the 12 months before, and the selected one. */
export const payPeriods = (selected) => {
  const today = new Date();
  const periods = Array.from({ length: 14 }, (_, i) => toPeriod(new Date(today.getFullYear(), today.getMonth() + 1 - i, 1)));
  return !selected || periods.includes(selected) ? periods : [...periods, selected].sort().reverse();
};
