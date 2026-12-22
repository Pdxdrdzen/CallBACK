import { useState } from 'react';
import { Linking, StyleSheet, Text, View } from 'react-native';
import { formatPhone, plural } from '../catalog';
import { colors, space, type } from '../theme';
import { Button, Card, LevelBadge, Notice } from '../ui';

function since(iso) {
  const minutes = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 60000));
  if (minutes < 1) return 'przed chwilą';
  if (minutes < 60) return `${minutes} min temu`;
  return `${Math.floor(minutes / 60)} godz. temu`;
}

export default function RemindersSection({ reminders, onAnswer }) {
  const ordered = [...reminders].sort(
    (a, b) =>
      (b.level === 'CRITICAL') - (a.level === 'CRITICAL') || new Date(a.firstEventAt) - new Date(b.firstEventAt),
  );
  return ordered.map((r) => <ReminderCard key={r.id} reminder={r} onAnswer={onAnswer} />);
}

function ReminderCard({ reminder, onAnswer }) {
  const [busy, setBusy] = useState(null);
  const [error, setError] = useState(null);
  const critical = reminder.level === 'CRITICAL';
  const who = reminder.contactName ?? formatPhone(reminder.sender) ?? 'Numer zastrzeżony';
  const what = [
    reminder.missedCallCount > 0
      ? plural(reminder.missedCallCount, 'nieodebrane połączenie', 'nieodebrane połączenia', 'nieodebranych połączeń')
      : null,
    reminder.messageCount > 0 ? plural(reminder.messageCount, 'wiadomość', 'wiadomości', 'wiadomości') : null,
  ]
    .filter(Boolean)
    .join(', ');

  const answer = async (value) => {
    setBusy(value);
    setError(null);
    try {
      await onAnswer(reminder.id, value);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(null);
    }
  };

  return (
    <Card style={[styles.card, critical && styles.critical]}>
      <View style={styles.head}>
        <LevelBadge id={reminder.level} label={critical ? 'Krytyczne' : 'Wysokie'} />
        <Text style={type.soft}>{since(reminder.firstEventAt)}</Text>
      </View>
      <Text style={styles.who}>{who}</Text>
      <Text style={styles.what}>{what}</Text>
      <Notice>{error}</Notice>
      <View style={styles.actions}>
        {reminder.sender ? (
          <Button label="Oddzwoń" icon="phone" onPress={() => Linking.openURL(`tel:${reminder.sender}`)} />
        ) : null}
        <Button
          kind="secondary"
          label="Zareagowałem"
          busy={busy === 'YES'}
          disabled={busy !== null}
          onPress={() => answer('YES')}
        />
        <Button
          kind="quiet"
          label="Przypomnij później"
          busy={busy === 'NO'}
          disabled={busy !== null}
          onPress={() => answer('NO')}
        />
      </View>
    </Card>
  );
}

const styles = StyleSheet.create({
  card: { borderWidth: 2, borderColor: colors.gold, paddingBottom: space(2) },
  critical: { borderColor: colors.critical },
  head: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
  who: { ...type.title, marginTop: space(3) },
  what: { ...type.body, marginBottom: space(4) },
  actions: { gap: space(2) },
});
