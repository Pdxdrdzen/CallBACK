export const ROLES = [
  {
    id: 'CRITICAL',
    label: 'Krytyczny',
    hint: 'Każdy SMS i nieodebrane połączenie to alarm. Przypominamy co kilka minut, aż zareagujesz.',
  },
  {
    id: 'HIGH',
    label: 'Wysoki',
    hint: 'Przypominamy o każdej wiadomości, ale rzadziej niż na poziomie krytycznym.',
  },
  {
    id: 'MEDIUM',
    label: 'Średni',
    hint: 'Zwykłe powiadomienie. Słowo alarmowe podbija priorytet.',
  },
  {
    id: 'LOW',
    label: 'Niski',
    hint: 'Ciche powiadomienie. Słowo alarmowe podbija priorytet.',
  },
  {
    id: 'NONE',
    label: 'Brak',
    hint: 'Zwykłe wiadomości pomijamy. Słowa alarmowe nadal działają.',
  },
];

export const LEVELS = [
  {
    id: 'HIGHEST',
    label: 'Najwyższy',
    hint: 'Podbija najmocniej: SMS od kontaktu o średnim priorytecie staje się krytyczny.',
  },
  {
    id: 'HIGH',
    label: 'Wysoki',
    hint: 'Podbija mocno: SMS od kontaktu o niskim priorytecie staje się wysoki.',
  },
  {
    id: 'MEDIUM',
    label: 'Średni',
    hint: 'Podbija lekko: SMS od kontaktu o niskim priorytecie staje się średni.',
  },
];

export const roleById = Object.fromEntries(ROLES.map((r) => [r.id, r]));
export const levelById = Object.fromEntries(LEVELS.map((l) => [l.id, l]));

export const SUGGESTED_KEYWORDS = ['pomocy', 'pilne', 'szpital', 'wypadek', 'zadzwoń'];

export const formatPhone = (number) =>
  number?.replace(/^(?:\+48)?(\d{3})(\d{3})(\d{3})$/, '$1 $2 $3');

export function plural(n, one, few, many) {
  if (n === 1) return `${n} ${one}`;
  const lastTwo = n % 100;
  const last = n % 10;
  return `${n} ${last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14) ? few : many}`;
}

export function greeting(firstName) {
  if (firstName) return `Cześć, ${firstName}!`;
  const hour = new Date().getHours();
  return hour >= 5 && hour < 18 ? 'Dzień dobry!' : 'Dobry wieczór!';
}
