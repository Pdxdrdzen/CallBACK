import { useState } from 'react';
import { Text, View } from 'react-native';
import { formatPhone } from '../catalog';
import { DEV_TOOLS } from '../config';
import { colors, space, type } from '../theme';
import { Button, Card, Field, Heading, List, Notice, Row } from '../ui';
import { setupChecks } from './SetupScreen';

export default function SettingsScreen({ phone, device, upload, onOpen, onLogout }) {
  const failing = setupChecks(device, upload, () => {}).filter((c) => !c.ok).length;
  return (
    <View>
      <Heading title="Ustawienia" />
      <List>
        <Row first icon="bell" title="Dźwięk i wibracja" note="Jak brzmi każdy poziom" onPress={() => onOpen('notifications')} />
        <Row
          icon={failing > 0 ? 'alert-triangle' : 'smartphone'}
          iconColor={failing > 0 ? colors.danger : colors.brand}
          title="Działanie na telefonie"
          note={failing > 0 ? `Do poprawienia: ${failing}` : 'Zgody i praca w tle'}
          onPress={() => onOpen('setup')}
        />
        <Row icon="user" title="Twój numer" note={formatPhone(phone) ?? 'Nie podano'} onPress={() => onOpen('phone')} />
        <Row icon="help-circle" title="Jak to działa" onPress={() => onOpen('help')} />
        {DEV_TOOLS ? <Row icon="terminal" title="Zdarzenia (dla programisty)" onPress={() => onOpen('events')} /> : null}
      </List>
      <Button kind="quiet" icon="log-out" label="Wyloguj" onPress={onLogout} style={{ marginTop: space(4) }} />
    </View>
  );
}

export function PhoneScreen({ phone, onSave, onBack }) {
  const [value, setValue] = useState(phone ?? '');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState({});

  const save = async () => {
    setBusy(true);
    setError({});
    try {
      await onSave(value.trim());
      onBack();
    } catch (e) {
      setError(e.fields?.phoneNumber ? { field: e.fields.phoneNumber } : { message: e.message });
      setBusy(false);
    }
  };

  return (
    <View>
      <Heading title="Twój numer" onBack={onBack} />
      <Notice>{error.message}</Notice>
      <Field
        label="Numer telefonu"
        value={value}
        onChangeText={setValue}
        keyboardType="phone-pad"
        autoComplete="tel"
        placeholder="600 000 000"
        error={error.field}
      />
      <Button label="Zapisz" onPress={save} busy={busy} disabled={!value.trim()} />
    </View>
  );
}

const HELP = [
  {
    title: 'Osoby',
    text: 'Każdej osobie nadajesz poziom ważności. SMS lub nieodebrane połączenie od osoby krytycznej to od razu alarm.',
  },
  {
    title: 'Słowa alarmowe',
    text: 'Słowo takie jak „pomocy” podnosi ważność SMS-a, nawet gdy pisze ktoś mniej ważny. Wielkość liter i polskie znaki nie mają znaczenia.',
  },
  {
    title: 'Przypomnienia',
    text: 'O sprawach krytycznych i wysokich przypominamy, aż oddzwonisz albo wybierzesz „Zareagowałem”. Przypomnienia na poziomie wysokim kończą się po 12 godzinach.',
  },
  {
    title: 'Bez internetu',
    text: 'Gdy nie ma sieci, telefon sam uruchomi alarm dla osób krytycznych.',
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
