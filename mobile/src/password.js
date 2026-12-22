export const PASSWORD_RULES = [
  { id: 'length', label: 'Co najmniej 8 znaków', test: (p) => p.length >= 8 },
  { id: 'letters', label: 'Mała i wielka litera', test: (p) => /\p{Ll}/u.test(p) && /\p{Lu}/u.test(p) },
  { id: 'digit', label: 'Cyfra', test: (p) => /[0-9]/.test(p) },
  { id: 'special', label: 'Znak specjalny, np. ! ? #', test: (p) => /[^\p{L}\p{N}\s]/u.test(p) },
];

export const isStrongPassword = (password) => PASSWORD_RULES.every((rule) => rule.test(password));
