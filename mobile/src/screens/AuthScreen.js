import { useCallback, useState } from 'react';
import { KeyboardAvoidingView, ScrollView, StyleSheet, Text, View } from 'react-native';
import { api } from '../api';
import { space, type } from '../theme';
import { Button, Field, Logo, Notice } from '../ui';
import RegisterScreen from './RegisterScreen';

export default function AuthScreen({ onAuthenticated }) {
  const [registering, setRegistering] = useState(false);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [fields, setFields] = useState({});
  const cancelRegistration = useCallback(() => setRegistering(false), []);

  if (registering) return <RegisterScreen onAuthenticated={onAuthenticated} onCancel={cancelRegistration} />;

  const submit = async () => {
    setBusy(true);
    setError(null);
    setFields({});
    try {
      await api.login(email.trim(), password);
      await onAuthenticated(false);
    } catch (e) {
      const invalid = e.fields ?? {};
      setFields(invalid);
      setError(Object.keys(invalid).length > 0 ? null : e.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <KeyboardAvoidingView style={styles.flex} behavior="padding">
      <ScrollView contentContainerStyle={styles.container} keyboardShouldPersistTaps="handled">
        <View style={styles.brand}>
          <Logo size={44} />
          <Text style={styles.tagline}>Nie przegap tego, co pilne.</Text>
        </View>

        <Text accessibilityRole="header" style={styles.title}>Logowanie</Text>

        <Notice>{error}</Notice>

        <Field
          label="E-mail"
          value={email}
          onChangeText={setEmail}
          autoCapitalize="none"
          autoComplete="email"
          keyboardType="email-address"
          placeholder="ty@przyklad.pl"
          error={fields.email}
        />
        <Field
          label="Hasło"
          value={password}
          onChangeText={setPassword}
          secureTextEntry
          autoComplete="current-password"
          error={fields.password}
        />

        <Button label="Zaloguj się" onPress={submit} busy={busy} disabled={!email || !password} style={styles.submit} />
        <Button
          kind="quiet"
          label="Nie mam jeszcze konta"
          onPress={() => {
            setError(null);
            setFields({});
            setPassword('');
            setRegistering(true);
          }}
        />
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  container: { flexGrow: 1, justifyContent: 'center', padding: space(5) },
  brand: { marginBottom: space(10) },
  tagline: { ...type.soft, marginTop: space(2) },
  title: { ...type.title, marginBottom: space(5) },
  submit: { marginTop: space(2), marginBottom: space(2) },
});
