import { useEffect, useState } from 'react';
import { BackHandler, Pressable, StyleSheet, Text, View } from 'react-native';
import { ROLES, roleById } from '../catalog';
import { colors, radius, space, type } from '../theme';
import { Button, Choice, Field, Heading, LevelBadge, Notice, Rule } from '../ui';

const EMPTY = { name: '', phoneNumber: '', priorityRole: 'MEDIUM' };

export default function ContactsScreen({ contacts, onSave, onDelete, kicker, footer }) {
  const [editing, setEditing] = useState(null);

  useEffect(() => {
    if (!editing) return undefined;
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      setEditing(null);
      return true;
    });
    return () => sub.remove();
  }, [editing]);

  if (editing) {
    return (
      <ContactForm
        initial={editing}
        onCancel={() => setEditing(null)}
        onSubmit={async (values) => {
          await onSave(values, editing.id);
          setEditing(null);
        }}
        onDelete={
          editing.id
            ? async () => {
                await onDelete(editing.id);
                setEditing(null);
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

  return (
    <View>
      <Heading kicker={kicker} title="Kto jest ważny?">
        Rola mówi, jak traktować zwykłą wiadomość od tej osoby. Babcia, która pisze tylko wtedy, gdy coś się
        dzieje, to rola krytyczna.
      </Heading>

      <Button kind="ghost" label="Dodaj kontakt" onPress={() => setEditing({ ...EMPTY })} />

      <Rule />

      {ordered.length === 0 ? (
        <Text style={styles.empty}>Lista jest pusta. Dodaj przynajmniej jedną osobę.</Text>
      ) : (
        ordered.map((contact) => (
          <Pressable
            key={contact.id}
            onPress={() => setEditing(contact)}
            style={({ pressed }) => [styles.row, pressed && styles.rowPressed]}
          >
            <View style={styles.rowMain}>
              <Text style={styles.name}>{contact.name}</Text>
              <Text style={styles.phone}>{contact.phoneNumber}</Text>
            </View>
            <LevelBadge id={contact.priorityRole} label={roleById[contact.priorityRole]?.label ?? '—'} />
          </Pressable>
        ))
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
      setError(e.message);
      setFields(e.fields ?? {});
      setBusy(false);
    }
  };

  return (
    <View>
      <Heading kicker={initial.id ? 'Edycja' : 'Nowy kontakt'} title={initial.id ? initial.name : 'Kto to jest?'} />

      <Notice>{error}</Notice>

      <Field label="Imię lub nazwa" value={values.name} onChangeText={set('name')} placeholder="Babcia" error={fields.name} />
      <Field
        label="Numer telefonu"
        value={values.phoneNumber}
        onChangeText={set('phoneNumber')}
        keyboardType="phone-pad"
        placeholder="+48 600 000 000"
        error={fields.phoneNumber}
      />

      <Text style={styles.label}>Rola</Text>
      <Choice options={ROLES} value={values.priorityRole} onChange={set('priorityRole')} />

      <View style={styles.actions}>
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
        <Button kind="quiet" label="Anuluj" onPress={onCancel} />
        {onDelete ? <Button kind="danger" label="Usuń kontakt" onPress={() => run(onDelete)} /> : null}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  empty: { ...type.medium, color: colors.muted, fontSize: 16 },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingVertical: space(4),
    paddingHorizontal: space(3),
    marginHorizontal: -space(3),
    borderRadius: radius.md,
  },
  rowPressed: { backgroundColor: colors.surface },
  rowMain: { flex: 1 },
  name: { ...type.strong, fontSize: 18, color: colors.text },
  phone: { ...type.body, marginTop: 2, fontSize: 14, color: colors.muted, letterSpacing: 0.3 },
  label: { ...type.label, color: colors.muted, marginBottom: space(2) },
  actions: { marginTop: space(6), gap: space(2) },
});