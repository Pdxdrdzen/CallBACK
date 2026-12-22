import { useCallback, useState } from 'react';
import { Alert, View } from 'react-native';
import { ROLES, formatPhone, roleById } from '../catalog';
import { EXAMPLE_CONTACTS } from '../examples';
import { space } from '../theme';
import { Button, Choice, EmptyState, Field, Heading, LevelBadge, List, Notice, Row } from '../ui';
import { useBack } from '../useBack';

const EMPTY = { name: '', phoneNumber: '', priorityRole: 'MEDIUM' };

export default function ContactsScreen({ contacts, onSave, onDelete, onEditing, onHelp, footer }) {
  const [editing, setEditing] = useState(null);

  const open = useCallback(
    (contact) => {
      setEditing(contact);
      onEditing?.();
    },
    [onEditing],
  );
  const close = useCallback(() => open(null), [open]);
  useBack(editing !== null, close);

  if (editing) {
    return (
      <ContactForm
        initial={editing}
        onCancel={close}
        onSubmit={async (values) => {
          await onSave(values, editing.id);
          close();
        }}
        onDelete={
          editing.id
            ? async () => {
                await onDelete(editing.id);
                close();
              }
            : null
        }
      />
    );
  }

  const ordered = [...contacts].sort(
    (a, b) =>
      ROLES.findIndex((r) => r.id === a.priorityRole) - ROLES.findIndex((r) => r.id === b.priorityRole) ||
      a.name.localeCompare(b.name, 'pl'),
  );
  const empty = ordered.length === 0;

  return (
    <View>
      <Heading title="Kontakty" />

      {empty ? (
        <EmptyState
          icon="users"
          title="Od kogo nie chcesz przegapić telefonu?"
          action="Dodaj kontakt"
          onAction={() => open({ ...EMPTY })}
          examples={EXAMPLE_CONTACTS.map((c) => ({
            title: c.name,
            level: c.priorityRole,
            label: roleById[c.priorityRole].label,
            onPress: () => open({ ...EMPTY, ...c }),
          }))}
          onHelp={onHelp}
        >
          Dodaj kontakt i ustaw mu priorytet. Im wyższy, tym głośniej damy znać o SMS-ie albo nieodebranym połączeniu.
        </EmptyState>
      ) : (
        <Button
          kind={footer ? 'secondary' : 'primary'}
          icon="plus"
          label="Dodaj kontakt"
          onPress={() => open({ ...EMPTY })}
          style={{ marginBottom: space(5) }}
        />
      )}

      {empty ? null : (
        <List>
          {ordered.map((contact, i) => (
            <Row
              key={contact.id}
              first={i === 0}
              title={contact.name}
              note={formatPhone(contact.phoneNumber)}
              right={<LevelBadge id={contact.priorityRole} label={roleById[contact.priorityRole]?.label ?? '—'} />}
              onPress={() => open(contact)}
            />
          ))}
        </List>
      )}

      {footer}
    </View>
  );
}

function ContactForm({ initial, onSubmit, onCancel, onDelete }) {
  const [values, setValues] = useState({
    name: initial.name ?? '',
    phoneNumber: initial.phoneNumber ?? '',
    priorityRole: initial.priorityRole ?? 'MEDIUM',
  });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [fields, setFields] = useState({});

  const set = (key) => (value) => setValues((v) => ({ ...v, [key]: value }));

  const run = async (action) => {
    setBusy(true);
    setError(null);
    setFields({});
    try {
      await action();
    } catch (e) {
      const invalid = e.fields ?? {};
      setFields(invalid);
      setError(Object.keys(invalid).length > 0 ? null : e.message);
      setBusy(false);
    }
  };

  const confirmDelete = () =>
    Alert.alert('Usunąć kontakt?', `Nie dostaniesz już powiadomień o SMS-ach i połączeniach od: ${initial.name}.`, [
      { text: 'Anuluj', style: 'cancel' },
      { text: 'Usuń', style: 'destructive', onPress: () => run(onDelete) },
    ]);

  return (
    <View>
      <Heading title={initial.id ? 'Edytuj kontakt' : 'Nowy kontakt'} onBack={onCancel} />

      <Notice>{error}</Notice>

      <Field label="Imię" value={values.name} onChangeText={set('name')} placeholder="np. Mama" error={fields.name} />
      <Field
        label="Numer telefonu"
        value={values.phoneNumber}
        onChangeText={set('phoneNumber')}
        keyboardType="phone-pad"
        placeholder="600 000 000"
        error={fields.phoneNumber}
      />
      <Choice label="Priorytet" options={ROLES} value={values.priorityRole} onChange={set('priorityRole')} />

      <View style={{ gap: space(2) }}>
        <Button
          label="Zapisz"
          busy={busy}
          disabled={!values.name.trim() || !values.phoneNumber.trim()}
          onPress={() =>
            run(() =>
              onSubmit({
                name: values.name.trim(),
                phoneNumber: values.phoneNumber.trim(),
                priorityRole: values.priorityRole,
              }),
            )
          }
        />
        {onDelete ? <Button kind="danger" icon="trash-2" label="Usuń kontakt" disabled={busy} onPress={confirmDelete} /> : null}
      </View>
    </View>
  );
}
