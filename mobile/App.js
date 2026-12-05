import { StatusBar } from 'expo-status-bar';
import { useCallback, useEffect, useState } from 'react';
import {
  AppState,
  FlatList,
  PermissionsAndroid,
  Platform,
  Pressable,
  StyleSheet,
  Switch,
  Text,
  View,
} from 'react-native';
import CallbackSensors from './modules/callback-sensors';

// Ekran testowy spike'a: pokazuje, które źródła zdarzeń działają na danym telefonie.
// Nie łączy się z backendem – wszystko zostaje na urządzeniu.

const COLORS = {
  critical: '#E11D48',
  high: '#D97706',
  medium: '#2563EB',
  low: '#64748B',
  ok: '#16A34A',
  bg: '#F8FAFC',
  card: '#FFFFFF',
  text: '#0F172A',
  muted: '#64748B',
  border: '#E2E8F0',
};

const KIND_COLORS = {
  EMERGENCY_ALERT: COLORS.critical,
  SMS: COLORS.high,
  CALL: COLORS.high,
  SMS_NOTIFICATION: COLORS.medium,
  CALL_NOTIFICATION: COLORS.medium,
  CALL_STATE: COLORS.low,
  OTHER: COLORS.low,
};

const RUNTIME_PERMISSIONS = [
  PermissionsAndroid.PERMISSIONS.RECEIVE_SMS,
  PermissionsAndroid.PERMISSIONS.READ_PHONE_STATE,
  PermissionsAndroid.PERMISSIONS.READ_CALL_LOG,
];

export default function App() {
  if (Platform.OS !== 'android') {
    return (
      <View style={styles.center}>
        <Text style={styles.text}>Spike działa tylko na Androidzie.</Text>
      </View>
    );
  }
  return <SpikeScreen />;
}

function SpikeScreen() {
  const [status, setStatus] = useState(null);
  const [events, setEvents] = useState([]);
  const [showOther, setShowOther] = useState(false);

  const refresh = useCallback(async () => {
    setStatus(CallbackSensors.getStatus());
    setEvents(await CallbackSensors.getRecentEvents());
  }, []);

  useEffect(() => {
    refresh();
    const subscription = CallbackSensors.addListener('onSensorEvent', (event) => {
      setEvents((prev) => [event, ...prev].slice(0, 200));
    });
    // Po powrocie z ustawień systemowych odświeżamy stan uprawnień.
    const appStateSub = AppState.addEventListener('change', (state) => {
      if (state === 'active') refresh();
    });
    return () => {
      subscription.remove();
      appStateSub.remove();
    };
  }, [refresh]);

  const requestPermissions = async () => {
    await PermissionsAndroid.requestMultiple(RUNTIME_PERMISSIONS);
    refresh();
  };

  const clear = async () => {
    await CallbackSensors.clearEvents();
    setEvents([]);
  };

  const visible = showOther ? events : events.filter((e) => e.kind !== 'OTHER');

  return (
    <View style={styles.container}>
      <StatusBar style="dark" />
      <Text style={styles.title}>CallBACK – test źródeł zdarzeń</Text>

      {status && (
        <View style={styles.card}>
          <Text style={styles.muted}>
            {status.manufacturer} {status.model} · API {status.sdkInt} · domyślne SMS:{' '}
            {status.defaultSmsPackage ?? 'brak'}
          </Text>
          <StatusRow label="A. SMS (RECEIVE_SMS)" ok={status.receiveSms} />
          <StatusRow label="B. Stan połączeń (READ_PHONE_STATE)" ok={status.readPhoneState} />
          <StatusRow label="B. Numer dzwoniącego (READ_CALL_LOG)" ok={status.readCallLog} />
          <StatusRow
            label="C. Rola filtrowania połączeń"
            ok={status.callScreeningRoleHeld === true}
            note={status.callScreeningRoleAvailable ? null : 'niedostępna'}
          />
          <StatusRow label="D. Dostęp do powiadomień" ok={status.notificationListenerEnabled} />
        </View>
      )}

      <View style={styles.buttons}>
        <Button label="Uprawnienia A/B" onPress={requestPermissions} />
        <Button
          label="Rola C"
          onPress={() => {
            if (!CallbackSensors.requestCallScreeningRole()) refresh();
          }}
        />
        <Button label="Dostęp D" onPress={() => CallbackSensors.openNotificationListenerSettings()} />
      </View>

      <View style={styles.listHeader}>
        <Text style={styles.subtitle}>Zdarzenia ({visible.length})</Text>
        <View style={styles.row}>
          <Text style={styles.muted}>inne powiadomienia</Text>
          <Switch value={showOther} onValueChange={setShowOther} />
          <Button label="Wyczyść" onPress={clear} />
        </View>
      </View>

      <FlatList
        data={visible}
        keyExtractor={(item) => item.id}
        renderItem={({ item }) => <EventRow event={item} />}
        ListEmptyComponent={
          <Text style={styles.muted}>
            Brak zdarzeń. Wyślij SMS na ten telefon, zadzwoń na niego albo wyzwól alert testowy.
          </Text>
        }
      />
    </View>
  );
}

function StatusRow({ label, ok, note }) {
  return (
    <View style={styles.statusRow}>
      <View style={[styles.dot, { backgroundColor: ok ? COLORS.ok : COLORS.critical }]} />
      <Text style={styles.text}>{label}</Text>
      <Text style={styles.muted}>{note ?? (ok ? 'aktywne' : 'brak')}</Text>
    </View>
  );
}

function EventRow({ event }) {
  const time = new Date(event.timestamp).toLocaleTimeString();
  return (
    <View style={[styles.event, { borderLeftColor: KIND_COLORS[event.kind] ?? COLORS.low }]}>
      <Text style={styles.eventHeader}>
        {event.kind} · {event.source} · {time}
      </Text>
      <Text style={styles.text}>{event.sender ?? '(brak nadawcy)'}</Text>
      {event.content ? <Text style={styles.text}>{event.content}</Text> : null}
      <Text style={styles.extras}>{JSON.stringify(event.extras)}</Text>
    </View>
  );
}

function Button({ label, onPress }) {
  return (
    <Pressable style={styles.button} onPress={onPress}>
      <Text style={styles.buttonText}>{label}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: COLORS.bg, paddingTop: 48, paddingHorizontal: 16 },
  center: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  title: { fontSize: 20, fontWeight: '700', color: COLORS.text, marginBottom: 12 },
  subtitle: { fontSize: 16, fontWeight: '600', color: COLORS.text },
  text: { color: COLORS.text, flexShrink: 1 },
  muted: { color: COLORS.muted, fontSize: 12 },
  card: {
    backgroundColor: COLORS.card,
    borderRadius: 8,
    borderWidth: 1,
    borderColor: COLORS.border,
    padding: 12,
    gap: 6,
  },
  statusRow: { flexDirection: 'row', alignItems: 'center', gap: 8 },
  dot: { width: 10, height: 10, borderRadius: 5 },
  buttons: { flexDirection: 'row', gap: 8, marginVertical: 12, flexWrap: 'wrap' },
  button: { backgroundColor: COLORS.medium, paddingVertical: 8, paddingHorizontal: 12, borderRadius: 6 },
  buttonText: { color: '#FFFFFF', fontWeight: '600' },
  listHeader: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  event: {
    backgroundColor: COLORS.card,
    borderLeftWidth: 4,
    borderRadius: 6,
    padding: 10,
    marginBottom: 8,
    gap: 2,
  },
  eventHeader: { fontSize: 11, fontWeight: '700', color: COLORS.muted },
  extras: { fontSize: 10, color: COLORS.muted, fontFamily: 'monospace' },
});
