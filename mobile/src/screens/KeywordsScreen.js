import { useCallback, useState } from 'react';
import { Alert, Pressable, StyleSheet, Text, View } from 'react-native';
import { LEVELS, SUGGESTED_KEYWORDS, levelById } from '../catalog';
import { colors, radius, space, touch, type } from '../theme';
import { Button, Choice, Field, Heading, Icon, LevelBadge, List, Notice, Row } from '../ui';
import { useBack } from '../useBack';

export default function KeywordsScreen({ keywords, onAdd, onDelete, onEditing, footer }) {
  const [adding, setAdding] = useState(false);
  const [error, setError] = useState(null);

  const toggle = useCallback(
    (value) => {
      setAdding(value);
      setError(null);
      onEditing?.();
    },
    [onEditing],
  );
  const close = useCallback(() => toggle(false), [toggle]);
  useBack(adding, close);

  if (adding) {
    return (
      <KeywordForm
        existing={keywords.map((k) => k.keyword)}
        onCancel={close}
        onSubmit={async (word, level) => {
          await onAdd(word, level);
          close();
        }}
      />
    );
  }

  const remove = async (id) => {
    setError(null);
    try {
      await onDelete(id);
    } catch (e) {
      setError(e.message);
    }
  };

  const confirmDelete = (k) =>
    Alert.alert('Usunąć słowo?', `„${k.keyword}” nie będzie już podnosić ważności wiadomości.`, [
      { text: 'Anuluj', style: 'cancel' },
      { text: 'Usuń', style: 'destructive', onPress: () => remove(k.id) },
    ]);

  const ordered = [...keywords].sort(
    (a, b) => LEVELS.findIndex((l) => l.id === a.level) - LEVELS.findIndex((l) => l.id === b.level),
  );
  const empty = ordered.length === 0;

  return (
    <View>
      <Heading title="Słowa alarmowe">SMS z takim słowem staje się ważniejszy.</Heading>

      <Notice>{error}</Notice>

      <Button
        kind={footer ? 'secondary' : 'primary'}
        icon="plus"
        label="Dodaj słowo"
        onPress={() => toggle(true)}
        style={styles.add}
      />

      {empty ? null : (
        <List>
          {ordered.map((k, i) => (
            <Row
              key={k.id}
              first={i === 0}
              title={k.keyword}
              right={
                <View style={styles.right}>
                  <LevelBadge id={k.level} label={levelById[k.level]?.label ?? k.level} />
                  <Pressable
                    accessibilityRole="button"
                    accessibilityLabel={`Usuń słowo ${k.keyword}`}
                    onPress={() => confirmDelete(k)}
                    style={styles.remove}
                  >
                    <Icon name="trash-2" size={20} color={colors.textSoft} />
                  </Pressable>
                </View>
              }
            />
          ))}
        </List>
      )}

      {footer}
    </View>
  );
}

function KeywordForm({ existing, onSubmit, onCancel }) {
  const [word, setWord] = useState('');
  const [level, setLevel] = useState('HIGHEST');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  const suggestions = SUGGESTED_KEYWORDS.filter((s) => !existing.includes(s));

  const submit = async () => {
    setBusy(true);
    setError(null);
    try {
      await onSubmit(word.trim(), level);
    } catch (e) {
      setError(e.fields?.keyword ?? e.message);
      setBusy(false);
    }
  };

  return (
    <View>
      <Heading title="Nowe słowo" onBack={onCancel} />
      <Notice>{error}</Notice>

      <Field label="Słowo" value={word} onChangeText={setWord} autoCapitalize="none" placeholder="np. pomocy" />
      {suggestions.length > 0 ? (
        <View style={styles.suggestions}>
          {suggestions.map((s) => (
            <Pressable key={s} accessibilityRole="button" onPress={() => setWord(s)} style={styles.suggestion}>
              <Text style={styles.suggestionText}>{s}</Text>
            </Pressable>
          ))}
        </View>
      ) : null}

      <Choice label="Jak bardzo podnosi ważność?" options={LEVELS} value={level} onChange={setLevel} />
      <Button label="Zapisz" busy={busy} disabled={!word.trim()} onPress={submit} />
    </View>
  );
}

const styles = StyleSheet.create({
  add: { marginBottom: space(5) },
  right: { flexDirection: 'row', alignItems: 'center', gap: space(1), marginRight: -space(3) },
  remove: { width: touch, height: touch, alignItems: 'center', justifyContent: 'center' },
  suggestions: { flexDirection: 'row', flexWrap: 'wrap', gap: space(2), marginTop: -space(2), marginBottom: space(5) },
  suggestion: {
    minHeight: touch,
    justifyContent: 'center',
    paddingHorizontal: space(4),
    borderRadius: radius.md,
    backgroundColor: colors.brandSoft,
  },
  suggestionText: { ...type.strong, fontSize: 16, color: colors.brand },
});
