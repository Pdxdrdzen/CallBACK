import { useState } from 'react';
import { Text, View } from 'react-native';
import { formatPhone } from '../catalog';
import { DEV_TOOLS } from '../config';
import { colors, space, type } from '../theme';
import { Button, Card, Field, Heading, List, Notice, Row } from '../ui';
import { setupChecks } from './SetupScreen';

export default function SettingsScreen({ profile, device, upload, onOpen, onLogout }) {
  const failing = setupChecks(device, upload, () => {}).filter((c) => !c.ok).length;
  return (
    <View>
      <Heading title="Ustawienia" />
      <List>
        <Row first icon="bell" title="Ustawienia powiadomień" note="Dźwięki i wibracje" onPress={() => onOpen('notifications')} />
        <Row
          icon={failing > 0 ? 'alert-triangle' : 'smartphone'}
          iconColor={failing > 0 ? colors.warning : colors.brand}
          title="Konfiguracja urządzenia"
          note={failing > 0 ? `Do ustawienia: ${failing}` : 'Wszystko gotowe!'}
          onPress={() => onOpen('setup')}
        />
        <Row icon="user" title="Twoje dane" note={[profile?.firstName, formatPhone(profile?.phoneNumber)].filter(Boolean).join(' · ') || 'Nie podano'} onPress={() => onOpen('profile')} />
        <Row icon="help-circle" title="Jak to działa" onPress={() => onOpen('help')} />
        {DEV_TOOLS ? <Row icon="terminal" title="Zdarzenia (dla programisty)" onPress={() => onOpen('events')} /> : null}
      </List>
      <Button kind="quiet" icon="log-out" label="Wyloguj" onPress={onLogout} style={{ marginTop: space(4) }} />
    </View>
  );
}

export function ProfileScreen({ profile, onSave, onBack }) {
  const [firstName, setFirstName] = useState(profile?.firstName ?? '');
  const [phone, setPhone] = useState(profile?.phoneNumber ?? '');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState({});

  const save = async () => {
    setBusy(true);
    setError({});
    try {
      await onSave({ firstName: firstName.trim(), phoneNumber: phone.trim() });
      onBack();
    } catch (e) {
      setError(Object.keys(e.fields ?? {}).length > 0 ? e.fields : { message: e.message });
      setBusy(false);
    }
  };

  return (
    <View>
      <Heading title="Twoje dane" onBack={onBack} />
      <Notice>{error.message}</Notice>
      <Field
        label="Imię"
        value={firstName}
        onChangeText={setFirstName}
        autoComplete="given-name"
        maxLength={50}
        error={error.firstName}
      />
      <Field
        label="Numer telefonu"
        value={phone}
        onChangeText={setPhone}
        keyboardType="phone-pad"
        autoComplete="tel"
        placeholder="600 000 000"
        error={error.phoneNumber}
      />
      <Button label="Zapisz" onPress={save} busy={busy} disabled={!phone.trim()} />
    </View>
  );
}

const HELP = [
  {
    title: 'Kontakty',
    text: 'Każdemu kontaktowi ustawiasz priorytet. Krytyczny oznacza, że SMS albo nieodebrane połączenie od razu włącza alarm.',
  },
  {
    title: 'Słowa alarmowe',
    text: 'Słowo takie jak „pomocy” podbija priorytet SMS-a, nawet gdy pisze ktoś o niskim priorytecie.',
  },
  {
    title: 'Przypomnienia',
    text: 'O sprawach krytycznych i wysokich przypominamy, aż oddzwonisz albo wybierzesz „Zareagowałem”. Przy wysokim priorytecie przypomnienia kończą się po 12 godzinach.',
  },
  {
    title: 'Bez internetu',
    text: 'Gdy nie ma sieci, telefon sam uruchomi alarm dla kontaktów o priorytecie krytycznym.',
  },
];

export function HelpScreen({ onBack }) {
  return (
    <View>
      <Heading title="Jak to działa" onBack={onBack} />
      {HELP.map((h) => (
        <Card key={h.title}>
          <Text style={type.heading}>{h.title}</Text>
          <Text style={[type.body, { marginTop: space(1) }]}>{h.text}</Text>
        </Card>
      ))}
    </View>
  );
}
