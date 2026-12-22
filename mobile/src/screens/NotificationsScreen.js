import { useState } from 'react';
import { Pressable, StyleSheet, Switch, Text, View } from 'react-native';
import CallbackSensors from '../../modules/callback-sensors';
import { colors, radius, space, touch, type } from '../theme';
import { Button, Card, Heading, LevelBadge, Notice } from '../ui';

// P1-11: jak brzmi każdy poziom. Reguły są na serwerze (P1-6), telefon buduje z nich kanały Androida.

const LEVELS = [
  { id: 'CRITICAL', label: 'Krytyczny', hint: 'Najpilniejsze sprawy.' },
  { id: 'HIGH', label: 'Wysoki', hint: 'Pilne wiadomości i połączenia.' },
  { id: 'MEDIUM', label: 'Średni', hint: 'Zwykłe wiadomości od Twoich kontaktów.' },
  { id: 'LOW', label: 'Niski', hint: 'Sprawy, które mogą poczekać.' },
];

const SOUNDS = [
  { id: 'ALARM', label: 'Alarm' },
  { id: 'LOUD', label: 'Głośno' },
  { id: 'DEFAULT', label: 'Zwykły' },
  { id: 'SILENT', label: 'Cisza' },
];

const VIBRATIONS = [
  { id: 'LONG', label: 'Długa' },
  { id: 'SHORT', label: 'Krótka' },
  { id: 'DEFAULT', label: 'Zwykła' },
  { id: 'NONE', label: 'Bez' },
];

export default function NotificationsScreen({ rules, onSave, onReset, onBack }) {
  return (
    <View>
      <Heading title="Ustawienia powiadomień" onBack={onBack}>
        {rules.length === 0 ? 'Nie udało się wczytać ustawień.' : null}
      </Heading>
      {LEVELS.map((level) => {
        const rule = rules.find((r) => r.level === level.id);
        return rule ? (
          <LevelCard key={level.id} level={level} rule={rule} onSave={onSave} onReset={onReset} />
        ) : null;
      })}
    </View>
  );
}

function LevelCard({ level, rule, onSave, onReset }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const canDnd = level.id === 'CRITICAL' || level.id === 'HIGH';

  const run = async (action) => {
    setBusy(true);
    setError(null);
    try {
      await action();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  const save = (change) =>
    run(() =>
      onSave(level.id, { sound: rule.sound, vibration: rule.vibration, overrideDnd: rule.overrideDnd, ...change }),
    );

  return (
    <Card style={busy && styles.busy}>
      <View style={styles.head}>
        <LevelBadge id={level.id} label={level.label} />
        <Button
          kind="quiet"
          icon="play"
          label="Posłuchaj"
          onPress={() => CallbackSensors.previewNotification(level.id)}
          style={styles.test}
        />
      </View>
      <Text style={type.soft}>{level.hint}</Text>
      <Notice>{error}</Notice>

      <Text style={styles.label}>Dźwięk</Text>
      <Segments options={SOUNDS} value={rule.sound} onChange={(sound) => save({ sound })} />

      <Text style={styles.label}>Wibracja</Text>
      <Segments options={VIBRATIONS} value={rule.vibration} onChange={(vibration) => save({ vibration })} />

      {canDnd ? (
        <View style={styles.dnd}>
          <Text style={styles.dndText}>Mimo „Nie przeszkadzać”</Text>
          <Switch
            accessibilityLabel="Mimo „Nie przeszkadzać”"
            value={rule.overrideDnd}
            onValueChange={(overrideDnd) => save({ overrideDnd })}
            trackColor={{ false: colors.control, true: colors.brand }}
            thumbColor={colors.card}
          />
        </View>
      ) : null}

      {rule.custom ? <Button kind="quiet" label="Przywróć domyślne" onPress={() => run(() => onReset(level.id))} /> : null}
    </Card>
  );
}

function Segments({ options, value, onChange }) {
  return (
    <View accessibilityRole="radiogroup" style={styles.segments}>
      {options.map((o) => {
        const active = o.id === value;
        return (
          <Pressable
            key={o.id}
            accessibilityRole="radio"
            accessibilityState={{ checked: active }}
            onPress={() => !active && onChange(o.id)}
            style={[styles.segment, active && styles.segmentActive]}
          >
            <Text maxFontSizeMultiplier={1.3} style={[styles.segmentText, active && styles.segmentTextActive]}>{o.label}</Text>
          </Pressable>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  busy: { opacity: 0.6 },
  head: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
  test: { marginRight: -space(4) },
  label: { ...type.strong, marginTop: space(4), marginBottom: space(2) },
  segments: { flexDirection: 'row', gap: space(1.5) },
  segment: {
    flex: 1,
    minHeight: touch,
    borderRadius: radius.sm,
    borderWidth: 1.5,
    borderColor: colors.control,
    alignItems: 'center',
    justifyContent: 'center',
  },
  segmentActive: { backgroundColor: colors.brand, borderColor: colors.brand },
  segmentText: { ...type.small, fontSize: 15, color: colors.text },
  segmentTextActive: { color: colors.onBrand },
  dnd: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', minHeight: touch, marginTop: space(3) },
  dndText: { ...type.strong, flex: 1 },
});
