export const ROLES = [
  {
    id: 'CRITICAL',
    label: 'Krytyczny',
    hint: 'Każdy SMS i nieodebrane połączenie to alarm. Przypomnienia co kilka minut, aż zareagujesz.',
  },
  {
    id: 'HIGH',
    label: 'Wysoki',
    hint: 'Każda wiadomość z przypomnieniem, ale rzadszym niż przy krytycznym.',
  },
  {
    id: 'MEDIUM',
    label: 'Średni',
    hint: 'Zwykłe powiadomienie. Słowo alarmowe podnosi je do alarmu.',
  },
  {
    id: 'LOW',
    label: 'Niski',
    hint: 'Cicho. Słowo alarmowe podnosi wiadomość do wysokiego priorytetu.',
  },
  {
    id: 'NONE',
    label: 'Brak',
    hint: 'Znam tę osobę, ale jej zwykłe wiadomości mnie nie interesują. Słowa alarmowe nadal działają.',
  },
];

export const LEVELS = [
  {
    id: 'HIGHEST',
    label: 'Najwyższy',
    hint: 'Od osoby ze średnią rolą robi alarm krytyczny.',
  },
  {
    id: 'HIGH',
    label: 'Wysoki',
    hint: 'Wyraźnie podnosi priorytet wiadomości.',
  },
  {
    id: 'MEDIUM',
    label: 'Średni',
    hint: 'Delikatnie podnosi priorytet.',
  },
];

export const roleById = Object.fromEntries(ROLES.map((r) => [r.id, r]));
export const levelById = Object.fromEntries(LEVELS.map((l) => [l.id, l]));

export const SUGGESTED_KEYWORDS = ['pomocy', 'pilne', 'szpital', 'wypadek', 'zadzwoń'];
