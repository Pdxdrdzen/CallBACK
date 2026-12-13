import { PermissionsAndroid, Platform, StyleSheet, Text, View } from 'react-native';
import CallbackSensors from '../../modules/callback-sensors';
import { colors, levelTone, space, type } from '../theme';
import { Button, Heading, Rule } from '../ui';

const PERMISSIONS = [
  PermissionsAndroid.PERMISSIONS.RECEIVE_SMS,
  PermissionsAndroid.PERMISSIONS.READ_PHONE_STATE,
  PermissionsAndroid.PERMISSIONS.READ_CALL_LOG,
  // P1-12: Android 13+ pyta o zgodę na powiadomienia
  ...(Platform.Version >= 33 ? [PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS] : []),
];

const KIND_LABELS = {
  SMS: 'SMS',
  CALL: 'połączenie',
  CALL_STATE: 'stan połączenia',
  CALL_LOG: 'rejestr połączeń',
};

const CALL_TYPES = {
  INCOMING: 'odebrane',
  OUTGOING: 'wychodzące',
  MISSED: 'nieodebrane',
  REJECTED: 'odrzucone',
  BLOCKED: 'zablokowane',
  VOICEMAIL: 'poczta głosowa',
};

export default function SensorsScreen({ device, events, upload, onRefresh, onClear }) {
  // Wpisy ze starych źródeł (powiadomienia, RCB – usunięte w P0-2) mogą zostać w pliku zdarzeń.
  const visible = events.filter((e) => KIND_LABELS[e.kind]);

  return (
    <View>
      <Heading kicker="diagnostyka" title="Co widzi telefon">
        Zdarzenia odebrane przez moduł natywny. SMS-y i połączenia z rejestru trafiają na serwer.
      </Heading>

      <UploadStatus upload={upload} onRefresh={onRefresh} />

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

const clock = (ms) => new Date(ms).toLocaleTimeString('pl-PL', { hour: '2-digit', minute: '2-digit', second: '2-digit' });

// P1-10: stan wysyłki na serwer – kolejka, ostatnie wysłane zdarzenie, ostatni błąd.
function UploadStatus({ upload, onRefresh }) {
  if (!upload) return null;
  const errorIsNewest = upload.lastError && (!upload.lastSentAt || upload.lastErrorAt > upload.lastSentAt);
  return (
    <View style={styles.upload}>
      <View style={styles.listHead}>
        <Text style={styles.listTitle}>Wysyłka na serwer</Text>
        <Text style={styles.clear} onPress={onRefresh}>
          odśwież
        </Text>
      </View>
      <Text style={styles.uploadLine}>
        {upload.pending === 0 ? 'Wszystko wysłane' : `W kolejce: ${upload.pending}`}
      </Text>
      {upload.lastSentAt ? (
        <Text style={styles.uploadMeta}>
          Ostatnio {clock(upload.lastSentAt)} · {upload.lastSent}
        </Text>
      ) : null}
      {errorIsNewest ? (
        <Text style={styles.uploadError}>
          {clock(upload.lastErrorAt)} · {upload.lastError}
        </Text>
      ) : null}
    </View>
  );
}

// Brak numeru znaczy co innego w zależności od źródła: stan połączenia (B) na MIUI nigdy go nie podaje,
// a w rejestrze połączeń brak numeru to numer zastrzeżony lub nieznany.
function senderFallback(event) {
  if (event.kind === 'CALL_STATE' || event.source === 'PHONE_STATE_BROADCAST') return 'bez numeru';
  if (event.extras?.presentation === 'RESTRICTED') return 'numer zastrzeżony';
  return 'numer ukryty';
}

function EventRow({ event }) {
  const time = new Date(event.timestamp).toLocaleTimeString('pl-PL', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
  const isSms = event.kind === 'SMS';
  const color = levelTone(isSms || event.kind === 'CALL' || event.kind === 'CALL_LOG' ? 'HIGH' : 'LOW').accent;
  const callType = event.extras?.callType;
  const state = callType
    ? `${CALL_TYPES[callType] ?? callType}, ${event.extras?.durationSec ?? 0} s`
    : event.extras?.state;
  return (
    <View style={styles.event}>
      <View style={[styles.eventMark, { backgroundColor: color }]} />
      <View style={styles.eventBody}>
        <Text style={styles.eventMeta}>
          {time} · {KIND_LABELS[event.kind] ?? event.kind}
          {state ? ` · ${state}` : ''}
        </Text>
        <Text style={styles.eventSender}>{event.sender ?? senderFallback(event)}</Text>
        {event.content ? <Text style={styles.eventContent}>{event.content}</Text> : null}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  actions: { gap: space(2) },
  upload: { marginTop: space(6), marginBottom: space(6) },
  uploadLine: { ...type.strong, fontSize: 17, color: colors.text },
  uploadMeta: { ...type.medium, marginTop: 4, fontSize: 13, color: colors.muted },
  uploadError: { ...type.medium, marginTop: 4, fontSize: 13, color: colors.gold },
  listHead: { flexDirection: 'row', justifyContent: 'space-between', marginBottom: space(3) },
  listTitle: { ...type.label, color: colors.text },
  clear: { ...type.strong, fontSize: 14, color: colors.gold },
  empty: { ...type.medium, color: colors.muted, fontSize: 16 },
  event: { flexDirection: 'row', paddingVertical: space(3.5), borderBottomWidth: 1, borderColor: colors.line },
  eventMark: { width: 3, borderRadius: 2, marginRight: space(3) },
  eventBody: { flex: 1 },
  eventMeta: { ...type.medium, fontSize: 12, color: colors.muted },
  eventSender: { ...type.strong, marginTop: 2, fontSize: 17, color: colors.text },
  eventContent: { ...type.body, marginTop: 2, fontSize: 15, lineHeight: 21, color: colors.textSoft },
});