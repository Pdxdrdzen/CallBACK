import { StyleSheet, Text, View } from 'react-native';
import { greeting, plural } from '../catalog';
import { colors, space, type } from '../theme';
import { Button, Card, Heading, List, Row } from '../ui';
import { setupChecks } from './SetupScreen';

export default function HomeScreen({ reminders, reminderCards, status, firstName, phone, contacts, keywords, device, upload, onOpen }) {
  const waiting = reminders.length > 0;
  const title = waiting ? 'Czeka na reakcję' : status === 'loading' ? 'Start' : greeting(firstName);

  return (
    <View>
      <Heading title={title}>
        {!waiting && status === 'ok' ? 'Na ten moment nie masz żadnych priorytetowych powiadomień.' : null}
      </Heading>
      {reminderCards}

      {phone === null ? (
        <Card>
          <Text style={type.heading}>Uzupełnij swoje dane</Text>
          <Text style={styles.cardText}>Na koncie brakuje Twojego numeru telefonu.</Text>
          <Button label="Uzupełnij" onPress={() => onOpen('profile')} />
        </Card>
      ) : null}

      {status === 'ok' && contacts.length === 0 ? (
        <Card>
          <Text style={type.heading}>Dodaj pierwszy kontakt</Text>
          <Text style={styles.cardText}>Damy Ci znać, gdy ktoś z Twojej listy zadzwoni albo napisze.</Text>
          <Button label="Dodaj kontakt" icon="plus" onPress={() => onOpen('contacts')} />
        </Card>
      ) : null}

      <SetupStatus
        checks={setupChecks(device, upload, () => {})}
        ready={status === 'ok' && contacts.length > 0}
        watched={contacts.length}
        words={keywords.length}
        onOpen={() => onOpen('setup')}
      />
    </View>
  );
}

function SetupStatus({ checks, ready, watched, words, onOpen }) {
  if (checks.length === 0) return null;
  if (checks.some((c) => !c.ok)) {
    return (
      <List>
        <Row
          first
          icon="alert-triangle"
          iconColor={colors.warning}
          title="Dokończ konfigurację urządzenia"
          note="Bez tego alarm może do Ciebie nie dotrzeć."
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
        note={`${plural(watched, 'kontakt', 'kontakty', 'kontaktów')}${words > 0 ? ` i ${plural(words, 'słowo alarmowe', 'słowa alarmowe', 'słów alarmowych')}` : ''}`}
      />
    </List>
  );
}

const styles = StyleSheet.create({
  cardText: { ...type.soft, marginTop: space(1), marginBottom: space(4) },
});
