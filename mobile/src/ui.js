import { ActivityIndicator, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { colors, levelTone, radius, space, type } from './theme';

export function Logo({ size = 28, tagline = false }) {
  return (
    <View>
      <View style={styles.logoRow}>
        <Text style={[styles.logoCall, { fontSize: size }]}>call</Text>
        <View style={[styles.logoTag, { paddingHorizontal: size * 0.24, borderRadius: size * 0.26 }]}>
          <Text style={[styles.logoBack, { fontSize: size * 0.8 }]}>BACK</Text>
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
        disabled && !busy ? styles.buttonDisabled : busy && styles.buttonInactive,
        style,
      ]}
    >
      {busy ? (
        <ActivityIndicator color={kind === 'primary' ? colors.onGold : colors.text} />
      ) : (
        <Text style={[styles.buttonText, styles[`buttonText_${kind}`], disabled && styles.buttonTextDisabled]}>{label}</Text>
      )}
    </Pressable>
  );
}

export function Field({ label, error, ...props }) {
  return (
    <View style={styles.field}>
      <Text style={styles.fieldLabel}>{label}</Text>
      <TextInput
        placeholderTextColor={colors.faint}
        selectionColor={colors.gold}
        cursorColor={colors.gold}
        style={[styles.input, error && styles.inputError]}
        {...props}
      />
      {error ? <Text style={styles.fieldError}>{error}</Text> : null}
    </View>
  );
}

export function LevelBadge({ id, label }) {
  const tone = levelTone(id);
  return (
    <View style={[styles.badge, { backgroundColor: tone.fill, borderColor: tone.border }]}>
      <Text style={[styles.badgeText, { color: tone.text }]}>{label}</Text>
    </View>
  );
}

export function Choice({ options, value, onChange }) {
  return (
    <View style={styles.choice}>
      {options.map((option) => {
        const active = option.id === value;
        return (
          <Pressable
            key={option.id}
            onPress={() => onChange(option.id)}
            style={[styles.choiceItem, active && styles.choiceItemActive]}
          >
            <View style={styles.choiceHead}>
              <View style={[styles.radio, active && styles.radioActive]}>
                {active ? <View style={styles.radioFill} /> : null}
              </View>
              <Text style={[styles.choiceLabel, active && styles.choiceLabelActive]}>{option.label}</Text>
            </View>
            {active ? <Text style={styles.choiceHint}>{option.hint}</Text> : null}
          </Pressable>
        );
      })}
    </View>
  );
}

export function Notice({ children }) {
  if (!children) return null;
  return (
    <View style={styles.notice}>
      <Text style={styles.noticeText}>{children}</Text>
    </View>
  );
}

export function Rule() {
  return <View style={styles.rule} />;
}

export function Arrow({ onPress }) {
  return (
    <Pressable onPress={onPress} hitSlop={14} style={({ pressed }) => [styles.arrow, pressed && styles.arrowPressed]}>
      {({ pressed }) => <Text style={[styles.arrowText, pressed && { color: colors.onGold }]}>→</Text>}
    </Pressable>
  );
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
  logoCall: { ...type.display, color: colors.text, marginRight: 4 },
  logoTag: { backgroundColor: colors.gold, paddingVertical: 1 },
  logoBack: { ...type.display, color: colors.onGold, letterSpacing: 0.5 },
  tagline: { ...type.medium, marginTop: space(3), color: colors.textSoft, fontSize: 16 },

  heading: { marginBottom: space(6) },
  kicker: { ...type.label, color: colors.gold, marginBottom: space(2) },
  title: { ...type.display, fontSize: 34, color: colors.text, lineHeight: 38 },
  lead: { ...type.body, marginTop: space(3), color: colors.textSoft, fontSize: 16, lineHeight: 23 },

  button: {
    minHeight: 54,
    paddingHorizontal: space(5),
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1.5,
  },
  button_primary: { backgroundColor: colors.gold, borderColor: colors.gold },
  button_ghost: { backgroundColor: 'transparent', borderColor: colors.lineStrong },
  button_quiet: { backgroundColor: 'transparent', borderColor: 'transparent', minHeight: 44 },
  button_danger: { backgroundColor: 'transparent', borderColor: colors.goldSoft },
  buttonPressed: { opacity: 0.8 },
  buttonInactive: { opacity: 0.7 },
  buttonDisabled: { backgroundColor: colors.surface, borderColor: colors.surface },
  buttonText: { ...type.strong, fontSize: 16 },
  buttonText_primary: { color: colors.onGold },
  buttonText_ghost: { color: colors.text },
  buttonText_quiet: { ...type.medium, color: colors.muted },
  buttonText_danger: { color: colors.gold },
  buttonTextDisabled: { color: colors.faint },

  field: { marginBottom: space(4) },
  fieldLabel: { ...type.label, color: colors.muted, marginBottom: space(2) },
  input: {
    ...type.medium,
    backgroundColor: colors.surface,
    borderRadius: radius.md,
    borderWidth: 1.5,
    borderColor: 'transparent',
    paddingHorizontal: space(4),
    paddingVertical: space(3.5),
    fontSize: 17,
    color: colors.text,
  },
  inputError: { borderColor: colors.gold },
  fieldError: { ...type.medium, marginTop: space(1.5), color: colors.gold, fontSize: 13 },

  badge: {
    alignSelf: 'flex-start',
    borderWidth: 1.5,
    borderRadius: radius.pill,
    paddingHorizontal: space(3),
    paddingVertical: 3,
  },
  badgeText: { ...type.strong, fontSize: 12, letterSpacing: 0.4 },

  choice: { gap: space(2) },
  choiceItem: {
    borderWidth: 1.5,
    borderColor: colors.line,
    borderRadius: radius.md,
    padding: space(4),
  },
  choiceItemActive: { borderColor: colors.gold, backgroundColor: colors.surface },
  choiceHead: { flexDirection: 'row', alignItems: 'center' },
  radio: {
    width: 20,
    height: 20,
    borderRadius: 10,
    borderWidth: 1.5,
    borderColor: colors.lineStrong,
    alignItems: 'center',
    justifyContent: 'center',
    marginRight: space(3),
  },
  radioActive: { borderColor: colors.gold },
  radioFill: { width: 10, height: 10, borderRadius: 5, backgroundColor: colors.gold },
  choiceLabel: { ...type.strong, fontSize: 17, color: colors.textSoft },
  choiceLabelActive: { color: colors.text },
  choiceHint: { ...type.body, marginTop: space(2), marginLeft: 32, color: colors.textSoft, fontSize: 14, lineHeight: 20 },

  notice: {
    padding: space(4),
    borderRadius: radius.md,
    borderWidth: 1.5,
    borderColor: colors.gold,
    marginBottom: space(4),
  },
  noticeText: { ...type.medium, color: colors.text, fontSize: 14, lineHeight: 20 },

  rule: { height: 1, backgroundColor: colors.line, marginVertical: space(6) },

  arrow: {
    width: 40,
    height: 40,
    borderRadius: 20,
    borderWidth: 1.5,
    borderColor: colors.gold,
    alignItems: 'center',
    justifyContent: 'center',
  },
  arrowPressed: { backgroundColor: colors.gold },
  arrowText: { ...type.strong, color: colors.gold, fontSize: 20, lineHeight: 24 },

  steps: { flexDirection: 'row', alignItems: 'center', gap: space(1.5), marginBottom: space(6) },
  step: { width: 32, height: 4, borderRadius: 2, backgroundColor: colors.line },
  stepDone: { backgroundColor: colors.gold },
  stepText: { ...type.medium, marginLeft: space(2), fontSize: 13, color: colors.muted },
});
