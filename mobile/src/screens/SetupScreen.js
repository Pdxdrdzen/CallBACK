import { PermissionsAndroid, Platform, StyleSheet, Text, View } from 'react-native';
import CallbackSensors from '../../modules/callback-sensors';
import { colors, space, type } from '../theme';
import { Button, Card, Heading, Icon, List, Row } from '../ui';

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
      title: 'Historia połączeń',
      why: 'Stąd CallBACK wie, kto dzwonił i czy połączenie zostało odebrane.',
      ok: device.readPhoneState && device.readCallLog,
      action: 'Zezwól',
      onFix: () => askPermissions(refresh),
    },
    {
      id: 'screening',
      title: 'Wykrywanie połączeń w tle',
      why: 'Dzięki temu CallBACK zauważy połączenie, nawet gdy aplikacja jest zamknięta.',
      ok: device.callScreeningRoleAvailable === false ? null : device.callScreeningRoleHeld === true,
      action: 'Włącz',
      onFix: () => {
        if (!CallbackSensors.requestCallScreeningRole()) refresh();
      },
    },
    {
      id: 'autostart',
      title: 'Autostart',
      why: 'Bez tego CallBACK nie zobaczy SMS-a, gdy aplikacja jest zamknięta. Włącz Autostart dla CallBACK, wróć tutaj i potwierdź.',
      ok: device.isMiui ? device.autostartConfirmed : null,
      action: 'Otwórz ustawienia',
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
      title: 'Praca w tle',
      why: 'Oszczędzanie baterii może opóźnić alarm o wiele minut.',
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
      title: 'Alarm mimo „Nie przeszkadzać”',
      why: 'Włącz pomijanie trybu „Nie przeszkadzać”. Inaczej w nocy telefon nie zadzwoni.',
      ok: device.criticalBypassDnd,
      action: 'Otwórz ustawienia',
      onFix: () => CallbackSensors.openSettings('criticalChannel'),
    },
    {
      id: 'server',
      title: 'Połączenie z serwerem',
      why: 'Ostatnia próba się nie udała. Sprawdź internet. CallBACK będzie próbował dalej.',
      ok: upload ? !lastError : null,
      action: 'Spróbuj teraz',
      onFix: () => {
        CallbackSensors.flushUploads();
        setTimeout(refresh, 3000);
      },
    },
  ].filter((c) => c.ok !== null && c.ok !== undefined);
}

export default function SetupScreen({ device, upload, onRefresh, onBack }) {
  const checks = setupChecks(device, upload, onRefresh);
  const failing = checks.filter((c) => !c.ok);
  const passing = checks.filter((c) => c.ok);

  return (
    <View>
      <Heading title="Działanie na telefonie" onBack={onBack}>
        {checks.length === 0
          ? 'Nie udało się sprawdzić ustawień telefonu.'
          : failing.length === 0
            ? 'Wszystko ustawione. CallBACK może działać w tle.'
            : 'Popraw te ustawienia, żeby nie przegapić alarmu.'}
      </Heading>
      {failing.map((check, i) => (
        <Card key={check.id}>
          <View style={styles.head}>
            <Icon name="alert-triangle" color={colors.danger} />
            <Text style={styles.title}>{check.title}</Text>
          </View>
          <Text style={styles.why}>{check.why}</Text>
          <View style={styles.actions}>
            <Button kind={i > 0 || check.confirm ? 'secondary' : 'primary'} label={check.action} onPress={check.onFix} />
            {check.confirm ? <Button kind={i > 0 ? 'secondary' : 'primary'} label="Mam włączone" onPress={check.confirm} /> : null}
          </View>
        </Card>
      ))}
      {passing.length > 0 ? (
        <List>
          {passing.map((check, i) => (
            <Row key={check.id} first={i === 0} icon="check" iconColor={colors.ok} title={check.title} />
          ))}
        </List>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  head: { flexDirection: 'row', alignItems: 'center', gap: space(3) },
  title: { ...type.heading, flex: 1 },
  why: { ...type.soft, marginTop: space(2) },
  actions: { gap: space(2), marginTop: space(4) },
});
