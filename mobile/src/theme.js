export const colors = {
  bg: '#F7F5FA',
  card: '#FFFFFF',
  line: '#E4DFEC',
  control: '#857D94',
  text: '#1C1629',
  textSoft: '#5A5368',
  brand: '#4B2A9B',
  brandSoft: '#ECE6F8',
  onBrand: '#FFFFFF',
  critical: '#C62828',
  gold: '#FFC23D',
  onGold: '#1C1629',
  ok: '#1E6B3C',
  warning: '#8A5300',
  danger: '#B3261E',
  dangerSoft: '#FCE9E7',
};

const LEVEL_TONES = {
  CRITICAL: { fill: colors.critical, border: colors.critical, text: colors.onBrand },
  HIGHEST: { fill: colors.critical, border: colors.critical, text: colors.onBrand },
  HIGH: { fill: colors.gold, border: colors.gold, text: colors.onGold },
  MEDIUM: { fill: colors.brandSoft, border: colors.brandSoft, text: colors.text },
  LOW: { fill: colors.card, border: colors.control, text: colors.text },
  NONE: { fill: colors.card, border: colors.line, text: colors.textSoft },
};

export const levelTone = (id) => LEVEL_TONES[id] ?? LEVEL_TONES.NONE;

const font = 'Atkinson';

export const type = {
  title: { fontFamily: font, fontWeight: '700', fontSize: 28, lineHeight: 34, color: colors.text },
  heading: { fontFamily: font, fontWeight: '700', fontSize: 20, lineHeight: 26, color: colors.text },
  strong: { fontFamily: font, fontWeight: '700', fontSize: 17, lineHeight: 24, color: colors.text },
  body: { fontFamily: font, fontWeight: '400', fontSize: 17, lineHeight: 24, color: colors.text },
  soft: { fontFamily: font, fontWeight: '400', fontSize: 16, lineHeight: 22, color: colors.textSoft },
  small: { fontFamily: font, fontWeight: '600', fontSize: 14, lineHeight: 18, color: colors.textSoft },
};

export const radius = { sm: 8, md: 12, lg: 16 };

export const touch = 48;

export const space = (n) => n * 4;
