import { useCallback, useEffect, useState } from 'react';
import { KeyboardAvoidingView, ScrollView, StyleSheet, Text, View } from 'react-native';
import { api } from '../api';
import { formatPhone } from '../catalog';
import { PASSWORD_RULES, isStrongPassword } from '../password';
import { colors, space, type } from '../theme';
import { Button, Field, Heading, Icon, Notice, Steps } from '../ui';
import { useBack } from '../useBack';

const CODE_LENGTH = 6;
const digits = (text) => text.replace(/\D/g, '');

export default function RegisterScreen({ onAuthenticated, onCancel }) {
  const [step, setStep] = useState(1);
  const [phone, setPhone] = useState('');
  const [sent, setSent] = useState(null);
  const [code, setCode] = useState('');
  const [verificationToken, setVerificationToken] = useState(null);
  const [firstName, setFirstName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [repeated, setRepeated] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [fields, setFields] = useState({});
  const wait = useCountdown(sent?.resendAt);

  const clearErrors = () => {
    setError(null);
    setFields({});
  };

  const edit = (setter) => (text) => {
    setter(text);
    clearErrors();
  };

  const back = useCallback(() => {
    setError(null);
    setFields({});
    if (step === 1) onCancel();
    else setStep(1);
  }, [step, onCancel]);
  useBack(true, back);

  const run = async (action) => {
    setBusy(true);
    clearErrors();
    try {
      await action();
    } catch (e) {
      const invalid = e.fields ?? {};
      if (invalid.verificationToken) {
        setSent(null);
        setStep(1);
        setError(invalid.verificationToken);
      } else {
        setFields(invalid);
        setError(Object.keys(invalid).length > 0 ? null : e.message);
      }
    } finally {
      setBusy(false);
    }
  };

  const sendCode = () =>
    run(async () => {
      const response = await api.sendPhoneCode(phone.trim());
      setSent({
        input: digits(phone),
        phone: response.phoneNumber,
        resendAt: Date.now() + response.resendAfter * 1000,
      });
      setCode('');
      setStep(2);
    });

  const confirmPhone = () => {
    if (sent && !sent.used && sent.input === digits(phone)) {
      clearErrors();
      setStep(2);
    } else {
      sendCode();
    }
  };

  const verifyCode = () =>
    run(async () => {
      const response = await api.verifyPhoneCode(sent.phone, code);
      setVerificationToken(response.verificationToken);
      setSent({ ...sent, used: true });
      setStep(3);
    });

  const createAccount = () =>
    run(async () => {
      await api.register({ firstName: firstName.trim(), email: email.trim(), password, verificationToken });
      await onAuthenticated(true);
    });

  const different = repeated.length > 0 && !password.startsWith(repeated);
  const ready = firstName.trim() && email.trim() && isStrongPassword(password) && password === repeated;

  return (
    <KeyboardAvoidingView style={styles.flex} behavior="padding">
      <ScrollView key={step} contentContainerStyle={styles.container} keyboardShouldPersistTaps="handled">
        {step === 1 ? (
          <>
            <Heading title="Twój numer telefonu" onBack={back}>
              Wyślemy na niego SMS z kodem, żeby sprawdzić, że należy do Ciebie.
            </Heading>
            <Steps current={1} total={3} />
            <Notice>{error}</Notice>
            <Field
              label="Numer telefonu"
              value={phone}
              onChangeText={edit(setPhone)}
              autoComplete="tel"
              keyboardType="phone-pad"
              maxLength={20}
              placeholder="600 000 000"
              error={fields.phoneNumber}
            />
            <Button label="Wyślij kod" onPress={confirmPhone} busy={busy} disabled={digits(phone).length < 9} />
          </>
        ) : null}

        {step === 2 ? (
          <>
            <Heading title="Wprowadź kod weryfikacyjny" onBack={back}>
              Wysłaliśmy wiadomość na numer {formatPhone(sent.phone)}.
            </Heading>
            <Steps current={2} total={3} />
            <Notice>{error}</Notice>
            <Field
              label="Kod z SMS-a"
              value={code}
              onChangeText={edit((text) => setCode(digits(text)))}
              autoComplete="sms-otp"
              keyboardType="number-pad"
              maxLength={CODE_LENGTH}
              placeholder="6 cyfr"
              error={fields.code}
            />
            <Button label="Dalej" onPress={verifyCode} busy={busy} disabled={code.length < CODE_LENGTH} />
            <Button
              kind="quiet"
              label={wait > 0 ? `Wyślij ponownie za ${wait} s` : 'Wyślij kod ponownie'}
              onPress={sendCode}
              disabled={busy || wait > 0}
              style={styles.second}
            />
          </>
        ) : null}

        {step === 3 ? (
          <>
            <Heading title="Twoje dane" onBack={back}>
              Numer {formatPhone(sent.phone)} jest potwierdzony.
            </Heading>
            <Steps current={3} total={3} />
            <Notice>{error}</Notice>
            <Field
              label="Imię"
              value={firstName}
              onChangeText={edit(setFirstName)}
              autoComplete="given-name"
              maxLength={50}
              error={fields.firstName}
            />
            <Field
              label="E-mail"
              value={email}
              onChangeText={edit(setEmail)}
              autoCapitalize="none"
              autoComplete="email"
              keyboardType="email-address"
              placeholder="ty@przyklad.pl"
              error={fields.email}
            />
            <Field
              label="Hasło"
              value={password}
              onChangeText={edit(setPassword)}
              secureTextEntry
              autoCapitalize="none"
              autoComplete="new-password"
              error={fields.password}
            />
            <View style={styles.rules}>
              {PASSWORD_RULES.map((rule) => (
                <Rule key={rule.id} label={rule.label} met={rule.test(password)} />
              ))}
            </View>
            <Field
              label="Powtórz hasło"
              value={repeated}
              onChangeText={edit(setRepeated)}
              secureTextEntry
              autoCapitalize="none"
              autoComplete="new-password"
              error={different ? 'Hasła nie są takie same' : null}
            />
            <Button label="Załóż konto" onPress={createAccount} busy={busy} disabled={!ready} />
          </>
        ) : null}
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

function Rule({ label, met }) {
  return (
    <View accessible accessibilityLabel={`${label}: ${met ? 'spełnione' : 'brakuje'}`} style={styles.rule}>
      <Icon name={met ? 'check' : 'circle'} size={18} color={met ? colors.ok : colors.control} />
      <Text style={[type.soft, met && styles.ruleMet]}>{label}</Text>
    </View>
  );
}

function useCountdown(until) {
  const [now, setNow] = useState(Date.now());
  useEffect(() => {
    if (!until) return undefined;
    setNow(Date.now());
    const timer = setInterval(() => {
      setNow(Date.now());
      if (Date.now() >= until) clearInterval(timer);
    }, 1000);
    return () => clearInterval(timer);
  }, [until]);
  return until ? Math.max(0, Math.ceil((until - now) / 1000)) : 0;
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  container: { flexGrow: 1, padding: space(5) },
  second: { marginTop: space(2) },
  rules: { gap: space(1), marginTop: -space(2), marginBottom: space(5) },
  rule: { flexDirection: 'row', alignItems: 'center', gap: space(2) },
  ruleMet: { color: colors.ok },
});
