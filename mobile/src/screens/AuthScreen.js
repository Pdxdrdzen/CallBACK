import { useState } from 'react';
import { KeyboardAvoidingView, ScrollView, StyleSheet, Text, View } from 'react-native';
import { api } from '../api';
import { space, type } from '../theme';
import { Button, Field, Logo, Notice } from '../ui';

export default function AuthScreen({ onAuthenticated }) {
  const [mode, setMode] = useState('login');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [phone, setPhone] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [fields, setFields] = useState({});

  const isLogin = mode === 'login';
  const ready = email && password && (isLogin || phone.trim());

  const submit = async () => {
    setBusy(true);
    setError(null);
    setFields({});
    try {
      if (isLogin) {
        await api.login(email.trim(), password);
      } else {
        await api.register(email.trim(), password, phone.trim());
      }
      await onAuthenticated(!isLogin);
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
          <Text style={styles.tagline}>Nie przegap ważnych osób.</Text>
        </View>

        <Text accessibilityRole="header" style={styles.mode}>{isLogin ? 'Logowanie' : 'Nowe konto'}</Text>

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
        {isLogin ? null : (
          <Field
            label="Twój numer telefonu"
            value={phone}
            onChangeText={setPhone}
            autoComplete="tel"
            keyboardType="phone-pad"
            placeholder="600 000 000"
            error={fields.phoneNumber}
          />
        )}
        <Field
          label="Hasło"
          value={password}
          onChangeText={setPassword}
          secureTextEntry
          autoComplete={isLogin ? 'current-password' : 'new-password'}
          placeholder={isLogin ? '' : 'Co najmniej 8 znaków'}
          error={fields.password}
        />

        <Button
          label={isLogin ? 'Zaloguj się' : 'Załóż konto'}
          onPress={submit}
          busy={busy}
          disabled={!ready}
          style={styles.submit}
        />
        <Button
          kind="quiet"
          label={isLogin ? 'Nie mam jeszcze konta' : 'Mam już konto'}
          onPress={() => {
            setMode(isLogin ? 'register' : 'login');
            setError(null);
            setFields({});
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
  mode: { ...type.title, marginBottom: space(5) },
  submit: { marginTop: space(2), marginBottom: space(2) },
});
