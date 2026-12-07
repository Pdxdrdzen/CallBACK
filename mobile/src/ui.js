import { ActivityIndicator, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { colors, fonts, levelColors, space } from './theme';

export function Logo({ size = 28, tagline = false }) {
  return (
    <View>
      <View style={styles.logoRow}>
        <Text style={[styles.logoCall, { fontSize: size }]}>call</Text>
        <View style={[styles.logoTag, { paddingHorizontal: size * 0.22, borderRadius: size * 0.18 }]}>
          <Text style={[styles.logoBack, { fontSize: size * 0.82 }]}>BACK</Text>
        </View>
      </View>
      {tagline ? <Text style={styles.tagline}>oddzwoń, zanim będzie za późno</Text> : null}
    </View>
  );
}

export function Heading({ kicker, title, children }) {
  return (
    <View style={styles.heading}>
      {kicker ? <Text style={styles.kicker}>{kicker}</Text> : null}
      <Text style={styles.title}>{title}</Text>
      {children ? <Text style={styles.lead}>{children}</Text> : null}
    </View>
  );
}

export function Button({ label, onPress, kind = 'primary', busy = false, disabled = false, style }) {
  const inactive = disabled || busy;
  return (
    <Pressable
      onPress={inactive ? undefined : onPress}
      style={({ pressed }) => [
        styles.button,
        styles[`button_${kind}`],
        pressed && !inactive && styles.buttonPressed,
        inactive && styles.buttonInactive,
        style,
      ]}
    >
      {busy ? (
        <ActivityIndicator color={kind === 'primary' ? colors.paper : colors.ink} />
      ) : (
        <Text style={[styles.buttonText, styles[`buttonText_${kind}`]]}>{label}</Text>
      )}
    </Pressable>
  );
}

export function Field({ label, error, ...props }) {
  return (
    <View style={styles.field}>
      <Text style={styles.fieldLabel}>{label}</Text>
      <TextInput
        placeholderTextColor={colors.muted}
        style={[styles.input, error && styles.inputError]}
        {...props}
      />
      {error ? <Text style={styles.fieldError}>{error}</Text> : null}
    </View>
  );
}

export function LevelBadge({ id, label }) {
  const color = levelColors[id] ?? colors.muted;
  return (
    <View style={[styles.badge, { borderColor: color }]}>
      <View style={[styles.badgeDot, { backgroundColor: color }]} />
      <Text style={[styles.badgeText, { color }]}>{label}</Text>
    </View>
  );
}

export function Choice({ options, value, onChange }) {
  return (
    <View style={styles.choice}>
      {options.map((option) => {
        const active = option.id === value;
        const color = levelColors[option.id] ?? colors.ink;
        return (
          <Pressable
            key={option.id}
            onPress={() => onChange(option.id)}
            style={[styles.choiceItem, active && { borderColor: color, backgroundColor: colors.card }]}
          >
            <View style={styles.choiceHead}>
              <View style={[styles.radio, active && { borderColor: color }]}>
                {active ? <View style={[styles.radioFill, { backgroundColor: color }]} /> : null}
              </View>
              <Text style={[styles.choiceLabel, active && { color }]}>{option.label}</Text>
            </View>
            {active ? <Text style={styles.choiceHint}>{option.hint}</Text> : null}
          </Pressable>
        );
      })}
    </View>
  );
}

export function Notice({ children, tone = 'error' }) {
  if (!children) return null;
  return (
    <View style={[styles.notice, tone === 'error' ? styles.noticeError : styles.noticeInfo]}>
      <Text style={[styles.noticeText, tone === 'error' && { color: colors.danger }]}>{children}</Text>
    </View>
  );
}

export function Rule() {
  return <View style={styles.rule} />;
}

export function Steps({ current, total }) {
  return (
    <View style={styles.steps}>
      {Array.from({ length: total }, (_, i) => (
        <View key={i} style={[styles.step, i < current && styles.stepDone]} />
      ))}
      <Text style={styles.stepText}>
        krok {current} z {total}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  logoRow: { flexDirection: 'row', alignItems: 'center' },
  logoCall: { fontFamily: fonts.serif, color: colors.ink, fontStyle: 'italic', marginRight: 3 },
  logoTag: { backgroundColor: colors.terracotta, paddingVertical: 1 },
  logoBack: { fontFamily: fonts.mono, color: colors.paper, fontWeight: '700', letterSpacing: 1 },
  tagline: { marginTop: space(2), color: colors.inkSoft, fontFamily: fonts.serif, fontStyle: 'italic' },

  heading: { marginBottom: space(5) },
  kicker: {
    fontFamily: fonts.mono,
    fontSize: 11,
    letterSpacing: 2,
    color: colors.terracotta,
    textTransform: 'uppercase',
    marginBottom: space(2),
  },
  title: { fontFamily: fonts.serif, fontSize: 28, color: colors.ink, lineHeight: 34 },
  lead: { marginTop: space(2), color: colors.inkSoft, fontSize: 15, lineHeight: 22 },

  button: {
    minHeight: 50,
    paddingHorizontal: space(5),
    borderRadius: 3,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1.5,
  },
  button_primary: { backgroundColor: colors.bottle, borderColor: colors.bottle },
  button_ghost: { backgroundColor: 'transparent', borderColor: colors.ink },
  button_quiet: { backgroundColor: 'transparent', borderColor: 'transparent', minHeight: 40 },
  button_danger: { backgroundColor: 'transparent', borderColor: colors.danger },
  buttonPressed: { opacity: 0.75 },
  buttonInactive: { opacity: 0.45 },
  buttonText: { fontFamily: fonts.mono, fontSize: 13, letterSpacing: 1.5, textTransform: 'uppercase' },
  buttonText_primary: { color: colors.paper, fontWeight: '700' },
  buttonText_ghost: { color: colors.ink, fontWeight: '700' },
  buttonText_quiet: { color: colors.inkSoft, textDecorationLine: 'underline' },
  buttonText_danger: { color: colors.danger, fontWeight: '700' },

  field: { marginBottom: space(4) },
  fieldLabel: {
    fontFamily: fonts.mono,
    fontSize: 11,
    letterSpacing: 1.5,
    color: colors.inkSoft,
    textTransform: 'uppercase',
    marginBottom: space(1.5),
  },
  input: {
    borderBottomWidth: 1.5,
    borderColor: colors.ink,
    paddingVertical: space(2),
    fontSize: 17,
    color: colors.ink,
  },
  inputError: { borderColor: colors.danger },
  fieldError: { marginTop: space(1), color: colors.danger, fontSize: 13 },

  badge: {
    flexDirection: 'row',
    alignItems: 'center',
    alignSelf: 'flex-start',
    borderWidth: 1,
    borderRadius: 2,
    paddingHorizontal: space(2),
    paddingVertical: 2,
  },
  badgeDot: { width: 6, height: 6, borderRadius: 3, marginRight: space(1.5) },
  badgeText: { fontFamily: fonts.mono, fontSize: 11, letterSpacing: 1, textTransform: 'uppercase' },

  choice: { gap: space(2) },
  choiceItem: { borderWidth: 1, borderColor: colors.line, borderRadius: 3, padding: space(3) },
  choiceHead: { flexDirection: 'row', alignItems: 'center' },
  radio: {
    width: 18,
    height: 18,
    borderRadius: 9,
    borderWidth: 1.5,
    borderColor: colors.muted,
    alignItems: 'center',
    justifyContent: 'center',
    marginRight: space(3),
  },
  radioFill: { width: 8, height: 8, borderRadius: 4 },
  choiceLabel: { fontSize: 16, color: colors.ink, fontWeight: '600' },
  choiceHint: { marginTop: space(2), marginLeft: 30, color: colors.inkSoft, fontSize: 13, lineHeight: 19 },

  notice: { padding: space(3), borderLeftWidth: 3, marginBottom: space(4) },
  noticeError: { borderColor: colors.danger, backgroundColor: colors.terracottaSoft },
  noticeInfo: { borderColor: colors.bottle, backgroundColor: colors.paperDeep },
  noticeText: { color: colors.ink, fontSize: 14, lineHeight: 20 },

  rule: { height: 1, backgroundColor: colors.line, marginVertical: space(5) },

  steps: { flexDirection: 'row', alignItems: 'center', gap: space(1.5), marginBottom: space(6) },
  step: { width: 28, height: 3, backgroundColor: colors.line },
  stepDone: { backgroundColor: colors.terracotta },
  stepText: { marginLeft: space(2), fontFamily: fonts.mono, fontSize: 11, color: colors.muted },
});
