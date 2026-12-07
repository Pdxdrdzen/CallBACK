export const colors = {
  bg: '#3A1A78',
  surface: '#46248C',
  surfaceHigh: '#53309E',
  line: 'rgba(255,255,255,0.16)',
  lineStrong: 'rgba(255,255,255,0.38)',
  text: '#FFFFFF',
  textSoft: 'rgba(255,255,255,0.80)',
  muted: 'rgba(255,255,255,0.56)',
  faint: 'rgba(255,255,255,0.32)',
  gold: '#FFC23D',
  goldSoft: '#FFE29E',
  onGold: '#2A1259',
};

const LEVEL_TONES = {
  CRITICAL: { fill: colors.gold, border: colors.gold, text: colors.onGold, accent: colors.gold },
  HIGHEST: { fill: colors.gold, border: colors.gold, text: colors.onGold, accent: colors.gold },
  HIGH: { fill: 'transparent', border: colors.gold, text: colors.gold, accent: colors.goldSoft },
  MEDIUM: { fill: 'transparent', border: colors.text, text: colors.text, accent: colors.text },
  LOW: { fill: 'transparent', border: colors.lineStrong, text: colors.muted, accent: 'rgba(255,255,255,0.45)' },
  NONE: { fill: 'transparent', border: colors.line, text: colors.faint, accent: 'rgba(255,255,255,0.18)' },
};

export const levelTone = (id) => LEVEL_TONES[id] ?? LEVEL_TONES.NONE;

export const font = 'Bricolage';

export const type = {
  display: { fontFamily: font, fontWeight: '800', letterSpacing: -0.6 },
  strong: { fontFamily: font, fontWeight: '700' },
  medium: { fontFamily: font, fontWeight: '500' },
  body: { fontFamily: font, fontWeight: '400' },
  label: { fontFamily: font, fontWeight: '600', fontSize: 12, letterSpacing: 1.4, textTransform: 'uppercase' },
};

export const radius = { sm: 8, md: 14, lg: 20, pill: 999 };

export const space = (n) => n * 4;
