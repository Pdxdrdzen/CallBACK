import { PermissionsAndroid, StyleSheet, Text, View } from 'react-native';
import CallbackSensors from '../../modules/callback-sensors';
import { colors, fonts, levelColors, space } from '../theme';
import { Button, Heading, Rule } from '../ui';

const PERMISSIONS = [
  PermissionsAndroid.PERMISSIONS.RECEIVE_SMS,
  PermissionsAndroid.PERMISSIONS.READ_PHONE_STATE,
  PermissionsAndroid.PERMISSIONS.READ_CALL_LOG,
];

const KIND_LABELS = {
  SMS: 'SMS',
  CALL: 'połączenie',
  CALL_STATE: 'stan połączenia',
  SMS_NOTIFICATION: 'powiadomienie SMS',
  CALL_NOTIFICATION: 'powiadomienie o połączeniu',
  EMERGENCY_ALERT: 'alert',
};

export default function SensorsScreen({ device, events, onRefresh, onClear }) {
  const visible = events.filter((e) => e.kind !== 'OTHER');

  return (
    <View>
      <Heading kicker="diagnostyka" title="Co widzi telefon">
        Podgląd zdarzeń odebranych przez moduł natywny. Nic stąd nie trafia jeszcze na serwer.
      </Heading>

      <View style={styles.actions}>
        <Button
          kind="ghost"
          label="Uprawnienia"
          onPress={async () => {
            await PermissionsAndroid.requestMultiple(PERMISSIONS);
            onRefresh();
          }}
        />
        <Button
          kind="ghost"
          label="Wykrywanie połączeń"
          disabled={device?.callScreeningRoleHeld === true}
          onPress={() => {
            if (!CallbackSensors.requestCallScreeningRole()) onRefresh();
          }}
        />
      </View>

      <Rule />

      <View style={styles.listHead}>
        <Text style={styles.listTitle}>Ostatnie zdarzenia · {visible.length}</Text>
        {visible.length > 0 ? (
          <Text style={styles.clear} onPress={onClear}>
            wyczyść
          </Text>
        ) : null}
      </View>

      {visible.length === 0 ? (
        <Text style={styles.empty}>Cisza. Wyślij SMS albo zadzwoń na ten telefon.</Text>
      ) : (
        visible.slice(0, 50).map((event) => <EventRow key={event.id} event={event} />)
      )}
    </View>
  );
}

function EventRow({ event }) {
  const time = new Date(event.timestamp).toLocaleTimeString('pl-PL', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
  const isSms = event.kind === 'SMS';
  const color = isSms || event.kind === 'CALL' ? levelColors.HIGH : levelColors.LOW;
  const state = event.extras?.state;
  return (
    <View style={styles.event}>
      <View style={[styles.eventMark, { backgroundColor: color }]} />
      <View style={styles.eventBody}>
        <Text style={styles.eventMeta}>
          {time} · {KIND_LABELS[event.kind] ?? event.kind}
          {state ? ` · ${state}` : ''}
        </Text>
        <Text style={styles.eventSender}>{event.sender ?? 'numer ukryty'}</Text>
        {event.content ? <Text style={styles.eventContent}>{event.content}</Text> : null}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  actions: { gap: space(2) },
  listHead: { flexDirection: 'row', justifyContent: 'space-between', marginBottom: space(3) },
  listTitle: { fontFamily: fonts.mono, fontSize: 12, letterSpacing: 1.5, textTransform: 'uppercase', color: colors.ink },
  clear: { fontFamily: fonts.mono, fontSize: 12, color: colors.terracotta },
  empty: { color: colors.muted, fontStyle: 'italic', fontFamily: fonts.serif, fontSize: 16 },
  event: { flexDirection: 'row', paddingVertical: space(3), borderBottomWidth: 1, borderColor: colors.line },
  eventMark: { width: 3, marginRight: space(3) },
  eventBody: { flex: 1 },
  eventMeta: { fontFamily: fonts.mono, fontSize: 11, color: colors.muted },
  eventSender: { marginTop: 2, fontSize: 16, color: colors.ink },
  eventContent: { marginTop: 2, fontFamily: fonts.serif, fontSize: 15, color: colors.inkSoft },
});
