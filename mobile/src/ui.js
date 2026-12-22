import Feather from '@expo/vector-icons/Feather';
import { ActivityIndicator, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { colors, levelTone, radius, space, touch, type } from './theme';

export function Icon({ name, size = 22, color = colors.brand }) {
  return <Feather name={name} size={size} color={color} importantForAccessibility="no" />;
}

export function Logo({ size = 40 }) {
  return (
    <View accessible accessibilityLabel="callBACK" style={styles.logo}>
      <Text style={[styles.logoText, { fontSize: size, lineHeight: size * 1.25 }]}>call</Text>
      <View style={[styles.logoTag, { paddingHorizontal: size * 0.2 }]}>
        <Text style={[styles.logoText, { fontSize: size * 0.85, lineHeight: size * 1.15 }]}>BACK</Text>
      </View>
    </View>
  );
}

export function Heading({ title, children, onBack }) {
  return (
    <View style={styles.heading}>
      {onBack ? (
        <Pressable accessibilityRole="button" onPress={onBack} style={styles.back}>
          <Icon name="arrow-left" />
          <Text style={styles.backText}>Wróć</Text>
        </Pressable>
      ) : null}
      <Text accessibilityRole="header" style={type.title}>
        {title}
      </Text>
      {children ? <Text style={styles.lead}>{children}</Text> : null}
    </View>
  );
}

const BUTTON_TEXT = {
  primary: colors.onBrand,
  secondary: colors.text,
  quiet: colors.brand,
  danger: colors.danger,
};

export function Button({ label, icon, onPress, kind = 'primary', busy = false, disabled = false, style }) {
  const inactive = disabled || busy;
  const color = disabled && !busy ? colors.textSoft : BUTTON_TEXT[kind];
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ disabled: inactive, busy }}
      disabled={inactive}
      onPress={onPress}
      style={({ pressed }) => [
        styles.button,
        styles[`button_${kind}`],
        disabled && !busy && kind === 'primary' && styles.buttonDisabled,
        pressed && styles.pressed,
        style,
      ]}
    >
      {busy ? (
        <ActivityIndicator color={color} />
      ) : (
        <>
          {icon ? <Icon name={icon} size={20} color={color} /> : null}
          <Text style={[styles.buttonText, icon && styles.buttonTextWithIcon, { color }]}>{label}</Text>
        </>
      )}
    </Pressable>
  );
}

export function Field({ label, error, ...props }) {
  return (
    <View style={styles.field}>
      <Text style={styles.fieldLabel}>{label}</Text>
      <TextInput
        accessibilityLabel={label}
        placeholderTextColor={colors.textSoft}
        selectionColor={colors.brand}
        cursorColor={colors.brand}
        style={[styles.input, error && styles.inputError]}
        {...props}
      />
      {error ? <Text style={styles.fieldError}>{error}</Text> : null}
    </View>
  );
}

export function Card({ children, style }) {
  return <View style={[styles.card, style]}>{children}</View>;
}

export function List({ children }) {
  return <View style={styles.list}>{children}</View>;
}

export function Row({ title, note, icon, iconColor, right, first = false, onPress }) {
  const content = (
    <>
      {icon ? <Icon name={icon} color={iconColor} /> : null}
      <View style={styles.rowMain}>
        <Text style={type.strong}>{title}</Text>
        {note ? <Text style={type.soft}>{note}</Text> : null}
      </View>
      {right ?? (onPress ? <Icon name="chevron-right" color={colors.control} /> : null)}
    </>
  );
  const base = [styles.row, !first && styles.rowLine];
  if (!onPress) return <View style={base}>{content}</View>;
  return (
    <Pressable
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [...base, pressed && styles.pressed]}
    >
      {content}
    </Pressable>
  );
}

export function EmptyState({ icon, title, children, action, onAction, examples, onHelp }) {
  return (
    <View>
      <Card style={styles.empty}>
        <View style={styles.emptyIcon}>
          <Icon name={icon} size={32} />
        </View>
        <Text accessibilityRole="header" style={styles.emptyTitle}>
          {title}
        </Text>
        <Text style={styles.emptyText}>{children}</Text>
        <Button icon="plus" label={action} onPress={onAction} style={styles.emptyAction} />
      </Card>
      <Text style={styles.examplesTitle}>Zacznij od przykładu</Text>
      <List>
        {examples.map((example, i) => (
          <Row
            key={example.title}
            first={i === 0}
            title={example.title}
            right={<LevelBadge id={example.level} label={example.label} />}
            onPress={example.onPress}
          />
        ))}
      </List>
      <Button kind="quiet" icon="help-circle" label="Nie wiesz, jak zacząć?" onPress={onHelp} style={styles.emptyHelp} />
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

export function Choice({ label, options, value, onChange }) {
  return (
    <View accessibilityRole="radiogroup" style={styles.field}>
      <Text style={styles.fieldLabel}>{label}</Text>
      <List>
        {options.map((option, i) => {
          const active = option.id === value;
          return (
            <Pressable
              key={option.id}
              accessibilityRole="radio"
              accessibilityState={{ checked: active }}
              onPress={() => onChange(option.id)}
              style={[styles.choice, i > 0 && styles.rowLine]}
            >
              <View style={[styles.radio, active && styles.radioActive]}>
                {active ? <View style={styles.radioFill} /> : null}
              </View>
              <View style={styles.rowMain}>
                <Text style={active ? type.strong : type.body}>{option.label}</Text>
                {active ? <Text style={type.soft}>{option.hint}</Text> : null}
              </View>
            </Pressable>
          );
        })}
      </List>
    </View>
  );
}

export function Notice({ children, action, onAction }) {
  if (!children) return null;
  return (
    <View accessibilityRole="alert" style={styles.notice}>
      <Icon name="alert-circle" color={colors.danger} />
      <View style={styles.rowMain}>
        <Text style={type.body}>{children}</Text>
        {onAction ? (
          <Pressable accessibilityRole="button" onPress={onAction} style={styles.noticeAction}>
            <Text style={styles.noticeActionText}>{action}</Text>
          </Pressable>
        ) : null}
      </View>
    </View>
  );
}

export function Steps({ current, total }) {
  return (
    <View style={styles.steps}>
      {Array.from({ length: total }, (_, i) => (
        <View key={i} style={[styles.step, i < current && styles.stepDone]} />
      ))}
      <Text style={styles.stepText}>
        Krok {current} z {total}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  logo: { flexDirection: 'row', alignItems: 'center', gap: 4 },
  logoText: { ...type.title },
  logoTag: { backgroundColor: colors.gold, borderRadius: radius.md },

  heading: { marginBottom: space(5) },
  back: { flexDirection: 'row', alignItems: 'center', alignSelf: 'flex-start', gap: space(2), minHeight: touch, paddingRight: space(4) },
  backText: { ...type.strong, color: colors.brand },
  lead: { ...type.soft, marginTop: space(2) },

  button: {
    flexDirection: 'row',
    gap: space(2),
    minHeight: 52,
    paddingHorizontal: space(5),
    paddingVertical: space(2),
    borderRadius: radius.md,
    borderWidth: 1.5,
    borderColor: 'transparent',
    alignItems: 'center',
    justifyContent: 'center',
  },
  button_primary: { backgroundColor: colors.brand },
  button_secondary: { backgroundColor: colors.card, borderColor: colors.control },
  button_quiet: { minHeight: touch },
  button_danger: { minHeight: touch },
  buttonDisabled: { backgroundColor: colors.line },
  buttonText: { ...type.strong, textAlign: 'center' },
  buttonTextWithIcon: { flexShrink: 1 },
  pressed: { opacity: 0.7 },

  field: { marginBottom: space(5) },
  fieldLabel: { ...type.strong, marginBottom: space(2) },
  input: {
    ...type.body,
    lineHeight: undefined,
    minHeight: 52,
    backgroundColor: colors.card,
    borderRadius: radius.md,
    borderWidth: 1.5,
    borderColor: colors.control,
    paddingHorizontal: space(4),
  },
  inputError: { borderColor: colors.danger },
  fieldError: { ...type.soft, marginTop: space(1), color: colors.danger },

  card: { backgroundColor: colors.card, borderRadius: radius.lg, padding: space(4), marginBottom: space(4) },
  list: { backgroundColor: colors.card, borderRadius: radius.lg, overflow: 'hidden' },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: space(3),
    minHeight: 64,
    paddingHorizontal: space(4),
    paddingVertical: space(3),
  },
  rowLine: { borderTopWidth: 1, borderColor: colors.line },
  rowMain: { flex: 1 },

  empty: { alignItems: 'center', paddingVertical: space(6) },
  emptyIcon: {
    width: 72,
    height: 72,
    borderRadius: 36,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colors.brandSoft,
  },
  emptyTitle: { ...type.heading, textAlign: 'center', marginTop: space(4) },
  emptyText: { ...type.soft, textAlign: 'center', marginTop: space(2) },
  emptyAction: { alignSelf: 'stretch', marginTop: space(5) },
  examplesTitle: { ...type.strong, marginTop: space(2), marginBottom: space(2) },
  emptyHelp: { marginTop: space(3), paddingHorizontal: 0 },

  badge: { borderWidth: 1.5, borderRadius: radius.sm, paddingHorizontal: space(2.5), paddingVertical: 3 },
  badgeText: { ...type.small, fontWeight: '700' },

  choice: { flexDirection: 'row', gap: space(3), minHeight: 56, paddingHorizontal: space(4), paddingVertical: space(4) },
  radio: {
    width: 24,
    height: 24,
    borderRadius: 12,
    borderWidth: 2,
    borderColor: colors.control,
    alignItems: 'center',
    justifyContent: 'center',
  },
  radioActive: { borderColor: colors.brand },
  radioFill: { width: 12, height: 12, borderRadius: 6, backgroundColor: colors.brand },

  notice: {
    flexDirection: 'row',
    gap: space(3),
    padding: space(4),
    borderRadius: radius.md,
    backgroundColor: colors.dangerSoft,
    marginBottom: space(5),
  },
  noticeAction: { minHeight: touch, justifyContent: 'center', alignSelf: 'flex-start', marginBottom: -space(3) },
  noticeActionText: { ...type.strong, color: colors.danger },

  steps: { flexDirection: 'row', alignItems: 'center', gap: space(2), marginBottom: space(5) },
  step: { width: 32, height: 6, borderRadius: 3, backgroundColor: colors.line },
  stepDone: { backgroundColor: colors.brand },
  stepText: { ...type.soft, marginLeft: space(1) },
});
