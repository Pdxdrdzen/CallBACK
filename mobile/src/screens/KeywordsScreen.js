import { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { LEVELS, SUGGESTED_KEYWORDS, levelById } from '../catalog';
import { colors, fonts, space } from '../theme';
import { Button, Choice, Field, Heading, LevelBadge, Notice, Rule } from '../ui';

export default function KeywordsScreen({ keywords, onAdd, onDelete, kicker, footer }) {
  const [word, setWord] = useState('');
  const [level, setLevel] = useState('HIGHEST');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [pendingDelete, setPendingDelete] = useState(null);

  const existing = new Set(keywords.map((k) => k.keyword));
  const suggestions = SUGGESTED_KEYWORDS.filter((s) => !existing.has(s));

  const add = async (value = word) => {
    if (!value.trim()) return;
    setBusy(true);
    setError(null);
    try {
      await onAdd(value.trim(), level);
      setWord('');
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };

  const remove = async (id) => {
    setError(null);
    try {
      await onDelete(id);
    } catch (e) {
      setError(e.message);
    } finally {
      setPendingDelete(null);
    }
  };

  const ordered = [...keywords].sort(
    (a, b) => LEVELS.findIndex((l) => l.id === a.level) - LEVELS.findIndex((l) => l.id === b.level),
  );

  return (
    <View>
      <Heading kicker={kicker} title="Słowa alarmowe">
        Słowo w SMS-ie podnosi priorytet wiadomości, nawet od osoby z niską rolą. Działa dla wszystkich
        kontaktów. Wielkość liter i polskie znaki nie mają znaczenia.
      </Heading>

      <Notice>{error}</Notice>

      <Field label="Słowo" value={word} onChangeText={setWord} autoCapitalize="none" placeholder="np. pomocy" />
      <Choice options={LEVELS} value={level} onChange={setLevel} />
      <Button label="Dodaj słowo" onPress={() => add()} busy={busy} disabled={!word.trim()} style={styles.add} />

      {suggestions.length > 0 ? (
        <View style={styles.suggestions}>
          <Text style={styles.suggestLabel}>Podpowiedzi</Text>
          <View style={styles.suggestRow}>
            {suggestions.map((s) => (
              <Pressable key={s} onPress={() => add(s)} style={styles.suggest}>
                <Text style={styles.suggestText}>+ {s}</Text>
              </Pressable>
            ))}
          </View>
        </View>
      ) : null}

      <Rule />

      {ordered.length === 0 ? (
        <Text style={styles.empty}>Brak słów. Bez nich liczy się tylko rola nadawcy.</Text>
      ) : (
        ordered.map((k) => (
          <View key={k.id} style={styles.row}>
            <Text style={styles.word}>{k.keyword}</Text>
            <LevelBadge id={k.level} label={levelById[k.level]?.label ?? k.level} />
            {pendingDelete === k.id ? (
              <Pressable onPress={() => remove(k.id)} style={styles.delete}>
                <Text style={[styles.deleteText, { color: colors.danger }]}>na pewno?</Text>
              </Pressable>
            ) : (
              <Pressable onPress={() => setPendingDelete(k.id)} style={styles.delete}>
                <Text style={styles.deleteText}>usuń</Text>
              </Pressable>
            )}
          </View>
        ))
      )}

      {footer}
    </View>
  );
}

const styles = StyleSheet.create({
  add: { marginTop: space(4) },
  suggestions: { marginTop: space(5) },
  suggestLabel: {
    fontFamily: fonts.mono,
    fontSize: 11,
    letterSpacing: 1.5,
    color: colors.inkSoft,
    textTransform: 'uppercase',
    marginBottom: space(2),
  },
  suggestRow: { flexDirection: 'row', flexWrap: 'wrap', gap: space(2) },
  suggest: {
    borderWidth: 1,
    borderStyle: 'dashed',
    borderColor: colors.inkSoft,
    paddingHorizontal: space(3),
    paddingVertical: space(1.5),
  },
  suggestText: { fontFamily: fonts.mono, color: colors.ink, fontSize: 13 },
  empty: { color: colors.muted, fontStyle: 'italic', fontFamily: fonts.serif, fontSize: 16 },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: space(3),
    paddingVertical: space(3.5),
    borderBottomWidth: 1,
    borderColor: colors.line,
  },
  word: { flex: 1, fontSize: 18, fontFamily: fonts.serif, color: colors.ink },
  delete: { paddingVertical: space(1), paddingLeft: space(2) },
  deleteText: { fontFamily: fonts.mono, fontSize: 12, color: colors.muted },
});
