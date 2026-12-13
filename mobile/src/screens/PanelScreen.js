import { useEffect, useMemo, useRef, useState } from 'react';
import { Animated, Pressable, StyleSheet, Text, View } from 'react-native';
import { ROLES } from '../catalog';
import { colors, levelTone, radius, space, type } from '../theme';
import { Arrow, Button, Field, Heading, Notice, Rule } from '../ui';
import { setupChecks } from './CheckSection';

const TIP_MS = 5500;

const GENERAL_TIPS = [
  'Ustawiając rolę krytyczną, każdy SMS i nieodebrane połączenie od tej osoby staje się alarmem.',
  'Rola wysoka daje przypomnienie przy każdej wiadomości, ale rzadsze niż krytyczna.',
  'Słowo o poziomie najwyższym od osoby z rolą niską podnosi wiadomość do wysokiego priorytetu.',
  'Rola brak wycisza zwykłe wiadomości tej osoby, ale słowa alarmowe dalej działają.',
  'Wiadomość z nieznanego numeru nie wywołuje alarmu.',
];

function buildTips(contacts, keywords) {
  const tips = [];
  const strongest = keywords.find((k) => k.level === 'HIGHEST') ?? keywords[0];
  const medium = contacts.find((c) => c.priorityRole === 'MEDIUM');
  const critical = contacts.find((c) => c.priorityRole === 'CRITICAL');
  if (strongest && medium) {
    tips.push(
      strongest.level === 'HIGHEST'
        ? `${medium.name} pisze „${strongest.keyword}”. Rola średnia i słowo najwyższe dają alarm krytyczny.`
        : `${medium.name} pisze „${strongest.keyword}”. Rola średnia i to słowo podnoszą wiadomość do wysokiego priorytetu.`,
    );
  }
  if (critical) {
    tips.push(`${critical.name} dzwoni, a ty nie odbierasz. Telefon przypomina co kilka minut, aż oddzwonisz.`);
  }
  return [...tips, ...GENERAL_TIPS];
}

export default function PanelScreen({ reminders, upload, phone, contacts, keywords, device, onOpen, onLogout, onSavePhone }) {
  const counts = Object.fromEntries(ROLES.map((r) => [r.id, 0]));
  contacts.forEach((c) => {
    counts[c.priorityRole] = (counts[c.priorityRole] ?? 0) + 1;
  });
  const watched = contacts.filter((c) => c.priorityRole === 'CRITICAL' || c.priorityRole === 'HIGH');
  const tips = useMemo(() => buildTips(contacts, keywords), [contacts, keywords]);

  return (
    <View>
      {phone === null ? <PhonePrompt onSave={onSavePhone} /> : null}
      {reminders}
      <Heading kicker={phone ?? 'twój panel'} title="Kogo pilnujemy" />

      <View style={styles.bar}>
        {ROLES.map((role) => {
          const n = counts[role.id];
          if (!n) return null;
          return <View key={role.id} style={[styles.barPart, { flex: n, backgroundColor: levelTone(role.id).accent }]} />;
        })}
        {contacts.length === 0 ? <View style={[styles.barPart, { flex: 1, backgroundColor: colors.line }]} /> : null}
      </View>

      <View style={styles.counts}>
        {ROLES.map((role) => (
          <View key={role.id} style={styles.count}>
            <Text style={[styles.countNumber, (role.id === 'CRITICAL' || role.id === 'HIGH') && styles.countGold, counts[role.id] === 0 && styles.countZero]}>
              {counts[role.id]}
            </Text>
            <Text style={styles.countLabel}>{role.label}</Text>
          </View>
        ))}
      </View>

      <Tips tips={tips} />

      <Section title="Z przypomnieniami" onOpen={() => onOpen('contacts')}>
        {watched.length === 0 ? (
          <Text style={styles.quiet}>Nikt nie ma roli krytycznej ani wysokiej.</Text>
        ) : (
          watched.map((c) => (
            <View key={c.id} style={styles.person}>
              <View style={[styles.personMark, { backgroundColor: levelTone(c.priorityRole).accent }]} />
              <Text style={styles.personName}>{c.name}</Text>
              <Text style={styles.personPhone}>{c.phoneNumber}</Text>
            </View>
          ))
        )}
      </Section>

      <Section title="Słowa alarmowe" onOpen={() => onOpen('keywords')}>
        {keywords.length === 0 ? (
          <Text style={styles.quiet}>Brak słów alarmowych.</Text>
        ) : (
          <View style={styles.words}>
            {keywords.map((k) => (
              <View key={k.id} style={[styles.word, k.level === 'HIGHEST' && styles.wordTop]}>
                <Text style={[styles.wordText, k.level === 'HIGHEST' && styles.wordTextTop]}>{k.keyword}</Text>
              </View>
            ))}
          </View>
        )}
      </Section>

      <Section title="Powiadomienia" onOpen={() => onOpen('notifications')}>
        <Text style={styles.note}>Dźwięk, wibracja i „Nie przeszkadzać” dla każdego poziomu.</Text>
      </Section>

      <Section title="Telefon" onOpen={() => onOpen('sensors')}>
        <SetupSummary device={device} upload={upload} onOpen={() => onOpen('sensors')} />
        <Text style={styles.note}>
          SMS-y i połączenia trafiają na serwer, a przypomnienia wracają jako powiadomienia na tym telefonie.
        </Text>
      </Section>

      <Rule />
      <Button kind="quiet" label="Wyloguj" onPress={onLogout} />
    </View>
  );
}

function Tips({ tips }) {
  const [index, setIndex] = useState(0);
  const fade = useRef(new Animated.Value(1)).current;
  const current = index % tips.length;

  const advance = () => {
    Animated.timing(fade, { toValue: 0, duration: 260, useNativeDriver: true }).start(({ finished }) => {
      if (!finished) return;
      setIndex((i) => (i + 1) % tips.length);
      Animated.timing(fade, { toValue: 1, duration: 420, useNativeDriver: true }).start();
    });
  };

  useEffect(() => {
    const timer = setInterval(advance, TIP_MS);
    return () => clearInterval(timer);
  }, [tips.length]);

  const shift = fade.interpolate({ inputRange: [0, 1], outputRange: [8, 0] });

  return (
    <Pressable onPress={advance} style={styles.tips}>
      <Text style={styles.tipsKicker}>Jak to działa</Text>
      <Animated.Text style={[styles.tipText, { opacity: fade, transform: [{ translateY: shift }] }]}>
        {tips[current]}
      </Animated.Text>
      <View style={styles.tipDots}>
        {tips.map((_, i) => (
          <View key={i} style={[styles.tipDot, i === current && styles.tipDotActive]} />
        ))}
      </View>
    </Pressable>
  );
}

function PhonePrompt({ onSave }) {
  const [value, setValue] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  const save = async () => {
    setBusy(true);
    setError(null);
    try {
      await onSave(value.trim());
    } catch (e) {
      setError(e.fields?.phoneNumber ?? e.message);
      setBusy(false);
    }
  };

  return (
    <View style={styles.prompt}>
      <Text style={styles.promptTitle}>Podaj swój numer</Text>
      <Text style={styles.promptText}>Aplikacja działa na numerach telefonów, więc to on będzie widoczny u góry.</Text>
      <Notice>{error}</Notice>
      <Field label="Numer" value={value} onChangeText={setValue} keyboardType="phone-pad" placeholder="+48 600 000 000" />
      <Button label="Zapisz numer" onPress={save} busy={busy} disabled={!value.trim()} />
    </View>
  );
}

function Section({ title, onOpen, children }) {
  return (
    <View style={styles.section}>
      <View style={styles.sectionHead}>
        <Text style={styles.sectionTitle}>{title}</Text>
        {onOpen ? <Arrow onPress={onOpen} /> : null}
      </View>
      {children}
    </View>
  );
}

// P1-15: skrót ekranu kontroli – nazwy ustawień, które trzeba poprawić.
function SetupSummary({ device, upload, onOpen }) {
  const checks = setupChecks(device, upload, () => {});
  const failing = checks.filter((c) => !c.ok);
  if (checks.length === 0) return null;
  if (failing.length === 0) {
    return (
      <View style={styles.deviceRow}>
        <Text style={styles.deviceLabel}>Czy CallBACK będzie działać?</Text>
        <Text style={styles.deviceState}>tak</Text>
      </View>
    );
  }
  return (
    <Pressable onPress={onOpen}>
      {failing.map((c) => (
        <View key={c.id} style={styles.deviceRow}>
          <Text style={styles.deviceLabel}>{c.title}</Text>
          <Text style={[styles.deviceState, styles.deviceOff]}>do poprawienia</Text>
        </View>
      ))}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  bar: { flexDirection: 'row', height: 12, gap: 3, marginBottom: space(4) },
  barPart: { borderRadius: 6 },
  counts: { flexDirection: 'row', justifyContent: 'space-between' },
  count: { alignItems: 'flex-start' },
  countNumber: { ...type.display, fontSize: 34, color: colors.text },
  countGold: { color: colors.gold },
  countZero: { color: colors.faint },
  countLabel: { ...type.medium, fontSize: 12, color: colors.muted },

  tips: { marginTop: space(8), backgroundColor: colors.surface, borderRadius: radius.lg, padding: space(5) },
  tipsKicker: { ...type.label, color: colors.gold, marginBottom: space(3) },
  tipText: { ...type.medium, color: colors.text, fontSize: 18, lineHeight: 26, minHeight: 78 },
  tipDots: { flexDirection: 'row', gap: space(1.5), marginTop: space(4) },
  tipDot: { width: 6, height: 6, borderRadius: 3, backgroundColor: colors.lineStrong },
  tipDotActive: { width: 18, backgroundColor: colors.gold },

  prompt: {
    borderWidth: 1.5,
    borderColor: colors.gold,
    borderRadius: radius.lg,
    padding: space(5),
    marginBottom: space(8),
  },
  promptTitle: { ...type.display, fontSize: 22, color: colors.text },
  promptText: { ...type.body, color: colors.textSoft, fontSize: 15, lineHeight: 21, marginTop: space(2), marginBottom: space(4) },

  section: { marginTop: space(9) },
  sectionHead: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: space(3),
  },
  sectionTitle: { ...type.label, fontSize: 13, color: colors.text },

  quiet: { ...type.medium, color: colors.muted, fontSize: 15 },
  person: { flexDirection: 'row', alignItems: 'center', paddingVertical: space(2.5) },
  personMark: { width: 4, height: 24, borderRadius: 2, marginRight: space(3) },
  personName: { ...type.strong, flex: 1, fontSize: 18, color: colors.text },
  personPhone: { ...type.body, fontSize: 14, color: colors.muted },

  words: { flexDirection: 'row', flexWrap: 'wrap', gap: space(2) },
  word: {
    borderWidth: 1.5,
    borderColor: colors.lineStrong,
    borderRadius: radius.pill,
    paddingHorizontal: space(3.5),
    paddingVertical: space(1.5),
  },
  wordTop: { borderColor: colors.gold },
  wordText: { ...type.medium, color: colors.text, fontSize: 16 },
  wordTextTop: { color: colors.gold },

  deviceRow: { flexDirection: 'row', justifyContent: 'space-between', paddingVertical: space(2.5) },
  deviceLabel: { ...type.medium, fontSize: 16, color: colors.text },
  deviceState: { ...type.strong, fontSize: 14, color: colors.textSoft },
  deviceOff: { color: colors.gold },
  note: { ...type.body, marginTop: space(3), color: colors.muted, fontSize: 14, lineHeight: 20 },
});
