import { StyleSheet, Text, View } from 'react-native';
import { ROLES } from '../catalog';
import { colors, fonts, levelColors, space } from '../theme';
import { Button, Heading, Rule } from '../ui';

export default function PanelScreen({ email, contacts, keywords, device, onOpen, onLogout }) {
  const counts = Object.fromEntries(ROLES.map((r) => [r.id, 0]));
  contacts.forEach((c) => {
    counts[c.priorityRole] = (counts[c.priorityRole] ?? 0) + 1;
  });
  const watched = contacts.filter((c) => c.priorityRole === 'CRITICAL' || c.priorityRole === 'HIGH');
  const strongest = keywords.find((k) => k.level === 'HIGHEST') ?? keywords[0];
  const parent = contacts.find((c) => c.priorityRole === 'MEDIUM');

  return (
    <View>
      <Heading kicker={email ?? 'panel'} title="Kogo pilnujemy" />

      <View style={styles.bar}>
        {ROLES.map((role) => {
          const n = counts[role.id];
          if (!n) return null;
          return <View key={role.id} style={{ flex: n, backgroundColor: levelColors[role.id] }} />;
        })}
        {contacts.length === 0 ? <View style={{ flex: 1, backgroundColor: colors.line }} /> : null}
      </View>

      <View style={styles.counts}>
        {ROLES.map((role) => (
          <View key={role.id} style={styles.count}>
            <Text style={[styles.countNumber, { color: levelColors[role.id] }]}>{counts[role.id]}</Text>
            <Text style={styles.countLabel}>{role.label}</Text>
          </View>
        ))}
      </View>

      <Section title="Z przypomnieniami" action="kontakty" onAction={() => onOpen('contacts')}>
        {watched.length === 0 ? (
          <Text style={styles.quiet}>Nikt nie ma roli krytycznej ani wysokiej.</Text>
        ) : (
          watched.map((c) => (
            <View key={c.id} style={styles.person}>
              <View style={[styles.personMark, { backgroundColor: levelColors[c.priorityRole] }]} />
              <Text style={styles.personName}>{c.name}</Text>
              <Text style={styles.personPhone}>{c.phoneNumber}</Text>
            </View>
          ))
        )}
      </Section>

      <Section title="Słowa alarmowe" action="słowa" onAction={() => onOpen('keywords')}>
        {keywords.length === 0 ? (
          <Text style={styles.quiet}>Brak słów alarmowych.</Text>
        ) : (
          <Text style={styles.words}>{keywords.map((k) => k.keyword).join('  ·  ')}</Text>
        )}
      </Section>

      {strongest && parent ? (
        <View style={styles.example}>
          <Text style={styles.exampleKicker}>przykład</Text>
          <Text style={styles.exampleText}>
            {parent.name} pisze „{strongest.keyword}”. Rola średnia i słowo {strongest.level === 'HIGHEST' ? 'najwyższe' : 'alarmowe'}
            {strongest.level === 'HIGHEST' ? ' dają alarm krytyczny.' : ' podnoszą priorytet wiadomości.'}
          </Text>
        </View>
      ) : null}

      <Section title="Telefon" action="czujniki" onAction={() => onOpen('sensors')}>
        <DeviceRow label="Odbiór SMS-ów" ok={device?.receiveSms} />
        <DeviceRow label="Stan połączeń" ok={device?.readPhoneState && device?.readCallLog} />
        <DeviceRow label="Wykrywanie połączeń w tle" ok={device?.callScreeningRoleHeld === true} />
        <Text style={styles.note}>
          Zdarzenia są na razie widoczne tylko na telefonie. Wysyłka na serwer i przypomnienia to kolejny etap.
        </Text>
      </Section>

      <Rule />
      <Button kind="quiet" label="Wyloguj" onPress={onLogout} />
    </View>
  );
}

function Section({ title, action, onAction, children }) {
  return (
    <View style={styles.section}>
      <View style={styles.sectionHead}>
        <Text style={styles.sectionTitle}>{title}</Text>
        {action ? (
          <Text style={styles.sectionAction} onPress={onAction}>
            {action} →
          </Text>
        ) : null}
      </View>
      {children}
    </View>
  );
}

function DeviceRow({ label, ok }) {
  return (
    <View style={styles.deviceRow}>
      <Text style={styles.deviceLabel}>{label}</Text>
      <Text style={[styles.deviceState, { color: ok ? levelColors.MEDIUM : colors.danger }]}>
        {ok ? 'działa' : 'wyłączone'}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  bar: { flexDirection: 'row', height: 10, gap: 2, marginBottom: space(3) },
  counts: { flexDirection: 'row', justifyContent: 'space-between' },
  count: { alignItems: 'flex-start' },
  countNumber: { fontFamily: fonts.serif, fontSize: 30 },
  countLabel: { fontFamily: fonts.mono, fontSize: 10, color: colors.muted, textTransform: 'uppercase', letterSpacing: 1 },

  section: { marginTop: space(8) },
  sectionHead: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'baseline',
    borderBottomWidth: 1.5,
    borderColor: colors.ink,
    paddingBottom: space(1.5),
    marginBottom: space(3),
  },
  sectionTitle: { fontFamily: fonts.mono, fontSize: 12, letterSpacing: 2, textTransform: 'uppercase', color: colors.ink },
  sectionAction: { fontFamily: fonts.mono, fontSize: 12, color: colors.terracotta },

  quiet: { color: colors.muted, fontStyle: 'italic', fontFamily: fonts.serif, fontSize: 15 },
  person: { flexDirection: 'row', alignItems: 'center', paddingVertical: space(2) },
  personMark: { width: 4, height: 22, marginRight: space(3) },
  personName: { flex: 1, fontSize: 17, color: colors.ink },
  personPhone: { fontFamily: fonts.mono, fontSize: 12, color: colors.muted },
  words: { fontFamily: fonts.serif, fontSize: 18, color: colors.ink, lineHeight: 28 },

  example: { marginTop: space(8), backgroundColor: colors.bottle, padding: space(5) },
  exampleKicker: {
    fontFamily: fonts.mono,
    fontSize: 10,
    letterSpacing: 2,
    textTransform: 'uppercase',
    color: colors.terracottaSoft,
    marginBottom: space(2),
  },
  exampleText: { color: colors.paper, fontFamily: fonts.serif, fontSize: 17, lineHeight: 25 },

  deviceRow: { flexDirection: 'row', justifyContent: 'space-between', paddingVertical: space(2) },
  deviceLabel: { fontSize: 15, color: colors.ink },
  deviceState: { fontFamily: fonts.mono, fontSize: 12, textTransform: 'uppercase', letterSpacing: 1 },
  note: { marginTop: space(3), color: colors.inkSoft, fontSize: 13, lineHeight: 19 },
});
