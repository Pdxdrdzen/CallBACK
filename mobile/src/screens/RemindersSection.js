import { Linking, StyleSheet, Text, View } from 'react-native';
import { colors, levelTone, radius, space, type } from '../theme';
import { Button } from '../ui';

// P1-12: otwarte przypomnienia na górze panelu (READAI §8). Jedno przypomnienie = jedna osoba.

function plural(n, one, few, many) {
  if (n === 1) return `${n} ${one}`;
  const lastTwo = n % 100;
  const last = n % 10;
  return `${n} ${last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14) ? few : many}`;
}

function since(iso) {
  const minutes = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 60000));
  if (minutes < 1) return 'przed chwilą';
  if (minutes < 60) return `${minutes} min temu`;
  const hours = Math.floor(minutes / 60);
  return `${hours} h ${minutes % 60} min temu`;
}

export default function RemindersSection({ reminders, onAnswer }) {
  if (!reminders?.length) return null;
  return (
    <View style={styles.wrap}>
      <Text style={styles.kicker}>Czeka na twoją reakcję</Text>
      {reminders.map((r) => (
        <ReminderCard key={r.id} reminder={r} onAnswer={onAnswer} />
      ))}
    </View>
  );
}

function ReminderCard({ reminder, onAnswer }) {
  const critical = reminder.level === 'CRITICAL';
  const who = reminder.contactName ?? reminder.sender ?? 'Numer zastrzeżony';
  const what = [
    reminder.missedCallCount > 0
      ? plural(reminder.missedCallCount, 'nieodebrane połączenie', 'nieodebrane połączenia', 'nieodebranych połączeń')
      : null,
    reminder.messageCount > 0 ? plural(reminder.messageCount, 'wiadomość', 'wiadomości', 'wiadomości') : null,
  ]
    .filter(Boolean)
    .join(', ');

  return (
    <View style={[styles.card, critical && styles.cardCritical]}>
      <Text style={[styles.level, { color: critical ? colors.gold : levelTone('HIGH').accent }]}>
        {critical ? 'Krytyczne' : 'Wysokie'} · {since(reminder.firstEventAt)}
      </Text>
      <Text style={styles.who}>{who}</Text>
      <Text style={styles.what}>{what}</Text>
      {reminder.remindersSent > 0 ? (
        <Text style={styles.meta}>Przypomniano już: {reminder.remindersSent}</Text>
      ) : null}
      <View style={styles.actions}>
        {reminder.sender ? (
          <Button
            kind="primary"
            label="Oddzwoń"
            style={styles.action}
            onPress={() => Linking.openURL(`tel:${reminder.sender}`)}
          />
        ) : null}
        <Button
          kind="ghost"
          label="Zareagowałem"
          style={styles.action}
          onPress={() => onAnswer(reminder.id, 'YES')}
        />
      </View>
      <Text style={styles.no} onPress={() => onAnswer(reminder.id, 'NO')}>
        Jeszcze nie – przypominaj dalej
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { marginBottom: space(8) },
  kicker: { ...type.label, color: colors.gold, marginBottom: space(3) },
  card: {
    borderWidth: 1.5,
    borderColor: colors.gold,
    borderRadius: radius.lg,
    padding: space(5),
    marginBottom: space(3),
  },
  cardCritical: { borderWidth: 3, backgroundColor: colors.surface },
  level: { ...type.label },
  who: { ...type.display, fontSize: 28, color: colors.text, marginTop: space(2) },
  what: { ...type.medium, fontSize: 17, color: colors.textSoft, marginTop: 2 },
  meta: { ...type.medium, fontSize: 13, color: colors.muted, marginTop: space(1) },
  actions: { gap: space(2), marginTop: space(4) },
  action: {},
  no: { ...type.strong, fontSize: 14, color: colors.muted, marginTop: space(3), textAlign: 'center' },
});
