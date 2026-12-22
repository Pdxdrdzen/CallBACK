import { StyleSheet, Text, View } from 'react-native';
import { plural } from '../catalog';
import { colors, space, type } from '../theme';
import { Button, Card, Heading, List, Row } from '../ui';
import { setupChecks } from './SetupScreen';

export default function HomeScreen({ reminders, reminderCards, status, phone, contacts, keywords, device, upload, onOpen }) {
  const waiting = reminders.length > 0;
  const title = waiting ? 'Czeka na reakcję' : status === 'ok' ? 'Nikt nie czeka' : 'Start';

  return (
    <View>
      <Heading title={title}>
        {!waiting && status === 'ok' ? 'Damy znać, gdy odezwie się ktoś ważny.' : null}
      </Heading>
      {reminderCards}

      {phone === null ? (
        <Card>
          <Text style={type.heading}>Podaj swój numer</Text>
          <Text style={styles.cardText}>Wpisz numer, na który dzwonią Twoi bliscy.</Text>
          <Button label="Dodaj numer" onPress={() => onOpen('phone')} />
        </Card>
      ) : null}

      {status === 'ok' && contacts.length === 0 ? (
        <Card>
          <Text style={type.heading}>Kto jest dla Ciebie ważny?</Text>
          <Text style={styles.cardText}>Dodaj pierwszą osobę, żebyśmy wiedzieli, kogo pilnować.</Text>
          <Button label="Dodaj kontakt" icon="plus" onPress={() => onOpen('contacts')} />
        </Card>
      ) : null}

      <SetupStatus
        checks={setupChecks(device, upload, () => {})}
        ready={status === 'ok' && contacts.length > 0}
        watched={contacts.filter((c) => c.priorityRole !== 'NONE').length}
        words={keywords.length}
        onOpen={() => onOpen('setup')}
      />
    </View>
  );
}

function SetupStatus({ checks, ready, watched, words, onOpen }) {
  if (checks.length === 0) return null;
  const failing = checks.filter((c) => !c.ok).length;
  if (failing > 0) {
    return (
      <List>
        <Row
          first
          icon="alert-triangle"
          iconColor={colors.danger}
          title="CallBACK może nie zadziałać"
          note={`${plural(failing, 'rzecz', 'rzeczy', 'rzeczy')} do poprawienia`}
          onPress={onOpen}
        />
      </List>
    );
  }
  if (!ready) return null;
  return (
    <List>
      <Row
        first
        icon="check-circle"
        iconColor={colors.ok}
        title="CallBACK działa"
        note={`Pilnuje ${plural(watched, 'osoby', 'osób', 'osób')}${words > 0 ? ` i ${plural(words, 'słowa', 'słów', 'słów')}` : ''}`}
      />
    </List>
  );
}

const styles = StyleSheet.create({
  cardText: { ...type.soft, marginTop: space(1), marginBottom: space(4) },
});
