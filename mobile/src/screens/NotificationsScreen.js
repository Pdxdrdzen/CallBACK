import { useState } from 'react';
import { Pressable, StyleSheet, Switch, Text, View } from 'react-native';
import CallbackSensors from '../../modules/callback-sensors';
import { colors, radius, space, type } from '../theme';
import { Heading, LevelBadge } from '../ui';

// P1-11: jak brzmi każdy poziom. Reguły są na serwerze (P1-6), telefon buduje z nich kanały Androida.

const LEVELS = [
  { id: 'CRITICAL', label: 'Krytyczny', hint: 'Alarm o osobie krytycznej albo najważniejszym słowie.' },
  { id: 'HIGH', label: 'Wysoki', hint: 'Ważna wiadomość lub połączenie.' },
  { id: 'MEDIUM', label: 'Średni', hint: 'Zwykła wiadomość od ważnej osoby.' },
  { id: 'LOW', label: 'Niski', hint: 'Mniej ważne zdarzenia.' },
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

export default function NotificationsScreen({ rules, onSave, onReset }) {
  return (
    <View>
      <Heading kicker="powiadomienia" title="Jak ma brzmieć">
        Dźwięk i wibracja dla każdego poziomu. „Nie przeszkadzać” można omijać tylko przy poziomach krytycznym i
        wysokim.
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
  const canDnd = level.id === 'CRITICAL' || level.id === 'HIGH';

  const save = async (change) => {
    setBusy(true);
    try {
      await onSave(level.id, {
        sound: rule.sound,
        vibration: rule.vibration,
        overrideDnd: rule.overrideDnd,
        ...change,
      });
    } finally {
      setBusy(false);
    }
  };

  return (
    <View style={[styles.card, busy && styles.busy]}>
      <View style={styles.head}>
        <LevelBadge id={level.id} label={level.label} />
        <Text style={styles.test} onPress={() => CallbackSensors.previewNotification(level.id)}>
          posłuchaj
        </Text>
      </View>
      <Text style={styles.hint}>{level.hint}</Text>

      <Text style={styles.label}>Dźwięk</Text>
      <Segments options={SOUNDS} value={rule.sound} onChange={(sound) => save({ sound })} />

      <Text style={styles.label}>Wibracja</Text>
      <Segments options={VIBRATIONS} value={rule.vibration} onChange={(vibration) => save({ vibration })} />

      {canDnd ? (
        <View style={styles.dnd}>
          <Text style={styles.dndText}>Mimo „Nie przeszkadzać”</Text>
          <Switch
            value={rule.overrideDnd}
            onValueChange={(overrideDnd) => save({ overrideDnd })}
            trackColor={{ false: colors.line, true: colors.gold }}
            thumbColor={colors.text}
          />
        </View>
      ) : null}

      {rule.custom ? (
        <Text style={styles.reset} onPress={() => onReset(level.id)}>
          Przywróć domyślne
        </Text>
      ) : null}
    </View>
  );
}

function Segments({ options, value, onChange }) {
  return (
    <View style={styles.segments}>
      {options.map((o) => {
        const active = o.id === value;
        return (
          <Pressable
            key={o.id}
            onPress={() => !active && onChange(o.id)}
            style={[styles.segment, active && styles.segmentActive]}
          >
            <Text style={[styles.segmentText, active && styles.segmentTextActive]}>{o.label}</Text>
          </Pressable>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    borderWidth: 1,
    borderColor: colors.line,
    borderRadius: radius.lg,
    padding: space(5),
    marginBottom: space(4),
  },
  busy: { opacity: 0.6 },
  head: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
  test: { ...type.strong, fontSize: 15, color: colors.gold },
  hint: { ...type.medium, fontSize: 14, color: colors.muted, marginTop: space(2) },
  label: { ...type.label, color: colors.textSoft, marginTop: space(4), marginBottom: space(2) },
  segments: { flexDirection: 'row', gap: space(1.5) },
  segment: {
    flex: 1,
    paddingVertical: space(2.5),
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.lineStrong,
    alignItems: 'center',
  },
  segmentActive: { backgroundColor: colors.gold, borderColor: colors.gold },
  segmentText: { ...type.strong, fontSize: 13, color: colors.text },
  segmentTextActive: { color: colors.onGold },
  dnd: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', marginTop: space(4) },
  dndText: { ...type.strong, fontSize: 16, color: colors.text },
  reset: { ...type.strong, fontSize: 14, color: colors.muted, marginTop: space(4) },
});
