import { useCallback, useState } from 'react';
import { Alert, Pressable, StyleSheet, Text, View } from 'react-native';
import { LEVELS, SUGGESTED_KEYWORDS, levelById } from '../catalog';
import { EXAMPLE_KEYWORDS } from '../examples';
import { colors, radius, space, touch, type } from '../theme';
import { Button, Choice, EmptyState, Field, Heading, Icon, LevelBadge, List, Notice, Row } from '../ui';
import { useBack } from '../useBack';

export default function KeywordsScreen({ keywords, onAdd, onDelete, onEditing, onHelp, footer }) {
  const [adding, setAdding] = useState(null);
  const [error, setError] = useState(null);

  const toggle = useCallback(
    (value) => {
      setAdding(value);
      setError(null);
      onEditing?.();
    },
    [onEditing],
  );
  const close = useCallback(() => toggle(null), [toggle]);
  useBack(adding !== null, close);

  if (adding) {
    return (
      <KeywordForm
        initial={adding}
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
    Alert.alert('Usunąć słowo?', `„${k.keyword}” nie będzie już podbijać priorytetu SMS-ów.`, [
      { text: 'Anuluj', style: 'cancel' },
      { text: 'Usuń', style: 'destructive', onPress: () => remove(k.id) },
    ]);

  const ordered = [...keywords].sort(
    (a, b) => LEVELS.findIndex((l) => l.id === a.level) - LEVELS.findIndex((l) => l.id === b.level),
  );
  const empty = ordered.length === 0;

  return (
    <View>
      <Heading title="Słowa alarmowe">
        {empty ? null : 'SMS z takim słowem dostaje wyższy priorytet i głośniejsze powiadomienie.'}
      </Heading>

      <Notice>{error}</Notice>

      {empty ? (
        <EmptyState
          icon="message-square"
          title="Jedno słowo i wiesz, że to pilne"
          action="Dodaj słowo"
          onAction={() => toggle({})}
          examples={EXAMPLE_KEYWORDS.map((k) => ({
            title: `„${k.keyword}”`,
            level: k.level,
            label: levelById[k.level].label,
            onPress: () => toggle(k),
          }))}
          onHelp={onHelp}
        >
          Gdy ktoś z Twoich kontaktów napisze „pomocy” albo „pilne”, podbijemy priorytet SMS-a, żeby nie zginął wśród innych.
        </EmptyState>
      ) : (
        <Button
          kind={footer ? 'secondary' : 'primary'}
          icon="plus"
          label="Dodaj słowo"
          onPress={() => toggle({})}
          style={styles.add}
        />
      )}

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

function KeywordForm({ initial, existing, onSubmit, onCancel }) {
  const [word, setWord] = useState(initial.keyword ?? '');
  const [level, setLevel] = useState(initial.level ?? 'HIGHEST');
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

      <Choice label="Jak mocno podbija priorytet?" options={LEVELS} value={level} onChange={setLevel} />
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
