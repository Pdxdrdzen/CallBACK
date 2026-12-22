import { StyleSheet, Text, View } from 'react-native';
import { colors, space, type } from '../theme';
import { Button, Heading } from '../ui';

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

export default function DevEventsScreen({ events, upload, onRefresh, onClear, onBack }) {
  // Wpisy ze starych źródeł (powiadomienia, RCB – usunięte w P0-2) mogą zostać w pliku zdarzeń.
  const visible = events.filter((e) => KIND_LABELS[e.kind]);

  return (
    <View>
      <Heading title="Zdarzenia" onBack={onBack} />

      <UploadStatus upload={upload} onRefresh={onRefresh} />

      <View style={styles.listHead}>
        <Text style={styles.listTitle}>Ostatnie zdarzenia · {visible.length}</Text>
        {visible.length > 0 ? <Button kind="quiet" label="Wyczyść" onPress={onClear} /> : null}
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
        <Button kind="quiet" label="Odśwież" onPress={onRefresh} />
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
  const callType = event.extras?.callType;
  const state = callType
    ? `${CALL_TYPES[callType] ?? callType}, ${event.extras?.durationSec ?? 0} s`
    : event.extras?.state;
  return (
    <View style={styles.event}>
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
  upload: { marginBottom: space(6) },
  uploadLine: { ...type.body },
  uploadMeta: { ...type.small },
  uploadError: { ...type.small, color: colors.danger },
  listHead: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', minHeight: 48 },
  listTitle: { ...type.strong },
  empty: { ...type.soft },
  event: { paddingVertical: space(3), borderBottomWidth: 1, borderColor: colors.line },
  eventBody: { flex: 1 },
  eventMeta: { ...type.small },
  eventSender: { ...type.strong },
  eventContent: { ...type.soft },
});
