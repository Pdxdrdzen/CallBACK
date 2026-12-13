import { PermissionsAndroid, Platform, StyleSheet, Text, View } from 'react-native';
import CallbackSensors from '../../modules/callback-sensors';
import { colors, radius, space, type } from '../theme';

// P1-15: „Czy CallBACK będzie działać?” – lista ustawień telefonu, bez których zdarzenia albo alarmy
// mogą przepaść. Aplikacja niczego nie przełącza sama: pokazuje stan i otwiera właściwy ekran.

export const PERMISSIONS = [
  PermissionsAndroid.PERMISSIONS.RECEIVE_SMS,
  PermissionsAndroid.PERMISSIONS.READ_PHONE_STATE,
  PermissionsAndroid.PERMISSIONS.READ_CALL_LOG,
  // P1-12: Android 13+ pyta o zgodę na powiadomienia
  ...(Platform.Version >= 33 ? [PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS] : []),
];

const askPermissions = async (refresh) => {
  await PermissionsAndroid.requestMultiple(PERMISSIONS);
  refresh();
};

/** Kolejne punkty kontroli. `ok: null` – nie dotyczy tego telefonu (punkt jest pomijany). */
export function setupChecks(device, upload, refresh) {
  if (!device) return [];
  const lastError = upload?.lastError && (!upload.lastSentAt || upload.lastErrorAt > upload.lastSentAt);
  return [
    {
      id: 'sms',
      title: 'Odbiór SMS-ów',
      why: 'Bez tej zgody CallBACK nie zobaczy żadnej wiadomości.',
      ok: device.receiveSms,
      action: 'Zezwól',
      onFix: () => askPermissions(refresh),
    },
    {
      id: 'calls',
      title: 'Rejestr połączeń',
      why: 'Stąd CallBACK wie, kto dzwonił i czy połączenie zostało odebrane.',
      ok: device.readPhoneState && device.readCallLog,
      action: 'Zezwól',
      onFix: () => askPermissions(refresh),
    },
    {
      id: 'screening',
      title: 'Wykrywanie połączeń w tle',
      why: 'Dzięki tej roli Android budzi CallBACK przy każdym połączeniu, nawet gdy aplikacja jest zamknięta.',
      ok: device.callScreeningRoleAvailable === false ? null : device.callScreeningRoleHeld === true,
      action: 'Włącz',
      onFix: () => {
        if (!CallbackSensors.requestCallScreeningRole()) refresh();
      },
    },
    {
      id: 'autostart',
      title: 'Autostart (MIUI)',
      why: 'Bez Autostartu MIUI nie uruchamia CallBACK, gdy aplikacja jest zamknięta – SMS przepada bezpowrotnie. Telefon nie zdradza tego ustawienia, więc potwierdź je sam.',
      ok: device.isMiui ? device.autostartConfirmed : null,
      action: 'Otwórz Autostart',
      onFix: () => CallbackSensors.openSettings('autostart'),
      confirm: device.isMiui && !device.autostartConfirmed
        ? () => {
            CallbackSensors.setAutostartConfirmed(true);
            refresh();
          }
        : null,
    },
    {
      id: 'battery',
      title: 'Działanie w tle bez ograniczeń',
      why: 'Oszczędzanie baterii potrafi wstrzymać wysyłkę zdarzeń i przypomnienia na wiele minut.',
      ok: device.ignoringBatteryOptimizations,
      action: 'Zezwól',
      onFix: () => CallbackSensors.openSettings('battery'),
    },
    {
      id: 'notifications',
      title: 'Powiadomienia',
      why: 'Przypomnienia o ważnych osobach przychodzą jako powiadomienia.',
      ok: device.notificationsEnabled && device.criticalChannelEnabled,
      action: 'Włącz',
      onFix: () =>
        device.notificationsEnabled ? CallbackSensors.openSettings('criticalChannel') : askPermissions(refresh),
    },
    {
      id: 'dnd',
      title: 'Krytyczne mimo „Nie przeszkadzać”',
      why: 'W ustawieniach kanału „Krytyczne” włącz omijanie trybu Nie przeszkadzać – inaczej nocą telefon nie zadzwoni.',
      ok: device.criticalBypassDnd,
      action: 'Otwórz kanał',
      onFix: () => CallbackSensors.openSettings('criticalChannel'),
    },
    {
      id: 'server',
      title: 'Połączenie z serwerem',
      why: lastError ? `Ostatnia próba: ${upload.lastError}` : 'Zdarzenia docierają na serwer.',
      ok: upload ? !lastError : null,
      action: 'Spróbuj teraz',
      onFix: () => {
        CallbackSensors.flushUploads();
        setTimeout(refresh, 3000);
      },
    },
  ].filter((c) => c.ok !== null && c.ok !== undefined);
}

export const failingCount = (checks) => checks.filter((c) => !c.ok).length;

export default function CheckSection({ device, upload, onRefresh }) {
  const checks = setupChecks(device, upload, onRefresh);
  if (checks.length === 0) return null;
  const failing = failingCount(checks);

  return (
    <View style={styles.wrap}>
      <Text style={styles.kicker}>Czy CallBACK będzie działać?</Text>
      <Text style={styles.summary}>
        {failing === 0 ? 'Tak. Wszystko ustawione.' : `Jeszcze nie. Do poprawienia: ${failing}.`}
      </Text>
      {checks.map((check) => (
        <CheckRow key={check.id} check={check} />
      ))}
    </View>
  );
}

function CheckRow({ check }) {
  return (
    <View style={[styles.row, !check.ok && styles.rowBad]}>
      <View style={styles.rowHead}>
        <Text style={[styles.mark, !check.ok && styles.markBad]}>{check.ok ? '✓' : '!'}</Text>
        <Text style={styles.title}>{check.title}</Text>
      </View>
      {!check.ok ? (
        <>
          <Text style={styles.why}>{check.why}</Text>
          <View style={styles.links}>
            <Text style={styles.link} onPress={check.onFix}>
              {check.action}
            </Text>
            {check.confirm ? (
              <Text style={styles.link} onPress={check.confirm}>
                Mam włączone
              </Text>
            ) : null}
          </View>
        </>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { marginBottom: space(8) },
  kicker: { ...type.label, color: colors.gold, marginBottom: space(2) },
  summary: { ...type.display, fontSize: 26, color: colors.text, marginBottom: space(4) },
  row: { paddingVertical: space(3), borderBottomWidth: 1, borderColor: colors.line },
  rowBad: {
    borderWidth: 1.5,
    borderColor: colors.gold,
    borderRadius: radius.md,
    paddingHorizontal: space(4),
    marginVertical: space(1.5),
  },
  rowHead: { flexDirection: 'row', alignItems: 'center' },
  mark: { ...type.strong, width: 26, fontSize: 18, color: colors.muted },
  markBad: { color: colors.gold },
  title: { ...type.strong, flex: 1, fontSize: 17, color: colors.text },
  why: { ...type.body, fontSize: 14, lineHeight: 20, color: colors.textSoft, marginTop: space(1.5), marginLeft: 26 },
  links: { flexDirection: 'row', gap: space(5), marginTop: space(2.5), marginLeft: 26 },
  link: { ...type.strong, fontSize: 15, color: colors.gold },
});
