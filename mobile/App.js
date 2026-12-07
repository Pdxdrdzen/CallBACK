import { StatusBar } from 'expo-status-bar';
import { useCallback, useEffect, useRef, useState } from 'react';
import { ActivityIndicator, AppState, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaProvider, useSafeAreaInsets } from 'react-native-safe-area-context';
import CallbackSensors from './modules/callback-sensors';
import { api } from './src/api';
import { clearSession, loadSession, markSetupDone, saveToken } from './src/session';
import { colors, space, type } from './src/theme';
import { Button, Logo, Notice, Steps } from './src/ui';
import AuthScreen from './src/screens/AuthScreen';
import ContactsScreen from './src/screens/ContactsScreen';
import KeywordsScreen from './src/screens/KeywordsScreen';
import PanelScreen from './src/screens/PanelScreen';
import SensorsScreen from './src/screens/SensorsScreen';

const TABS = [
  { id: 'panel', label: 'Panel' },
  { id: 'contacts', label: 'Kontakty' },
  { id: 'keywords', label: 'Słowa' },
  { id: 'sensors', label: 'Telefon' },
];

export default function App() {
  return (
    <SafeAreaProvider>
      <Main />
    </SafeAreaProvider>
  );
}

function Main() {
  const insets = useSafeAreaInsets();
  const [phase, setPhase] = useState('loading');
  const [token, setToken] = useState(null);
  const [tab, setTab] = useState('panel');
  const [contacts, setContacts] = useState([]);
  const [keywords, setKeywords] = useState([]);
  const [profile, setProfile] = useState(null);
  const [loadError, setLoadError] = useState(null);
  const [device, setDevice] = useState(null);
  const [events, setEvents] = useState([]);
  const scrollRef = useRef(null);

  const logout = useCallback(async () => {
    await clearSession();
    setToken(null);
    setContacts([]);
    setKeywords([]);
    setProfile(null);
    setTab('panel');
    setPhase('auth');
  }, []);

  const guard = useCallback(
    async (action) => {
      try {
        return await action();
      } catch (e) {
        if (e.unauthorized) await logout();
        throw e;
      }
    },
    [logout],
  );

  const reload = useCallback(
    async (currentToken = token) => {
      if (!currentToken) return;
      setLoadError(null);
      try {
        const [c, k, me] = await guard(() =>
          Promise.all([api.contacts(currentToken), api.keywords(currentToken), api.me(currentToken)]),
        );
        setContacts(c);
        setKeywords(k);
        setProfile(me);
      } catch (e) {
        setLoadError(e.message);
      }
    },
    [token, guard],
  );

  const refreshDevice = useCallback(async () => {
    try {
      setDevice(CallbackSensors.getStatus());
      setEvents(await CallbackSensors.getRecentEvents());
    } catch {
      setDevice(null);
    }
  }, []);

  useEffect(() => {
    loadSession().then(({ token: saved, setupDone }) => {
      if (!saved) {
        setPhase('auth');
        return;
      }
      setToken(saved);
      setPhase(setupDone ? 'app' : 'setup-contacts');
      reload(saved);
    });
    refreshDevice();
    const sub = CallbackSensors.addListener('onSensorEvent', (event) => {
      setEvents((prev) => [event, ...prev].slice(0, 200));
    });
    const appSub = AppState.addEventListener('change', (state) => {
      if (state === 'active') refreshDevice();
    });
    return () => {
      sub.remove();
      appSub.remove();
    };
  }, []);

  useEffect(() => {
    scrollRef.current?.scrollTo({ y: 0, animated: false });
  }, [tab, phase]);

  const onAuthenticated = async (newToken, isNew) => {
    await saveToken(newToken);
    setToken(newToken);
    await reload(newToken);
    setPhase(isNew ? 'setup-contacts' : 'app');
    if (!isNew) await markSetupDone();
  };

  const saveContact = async (values, id) => {
    await guard(() => (id ? api.updateContact(token, id, values) : api.createContact(token, values)));
    await reload();
  };
  const deleteContact = async (id) => {
    await guard(() => api.deleteContact(token, id));
    await reload();
  };
  const addKeyword = async (word, level) => {
    await guard(() => api.createKeyword(token, word, level));
    await reload();
  };
  const deleteKeyword = async (id) => {
    await guard(() => api.deleteKeyword(token, id));
    await reload();
  };
  const savePhone = async (phoneNumber) => {
    setProfile(await guard(() => api.updateMe(token, phoneNumber)));
  };
  const clearEvents = async () => {
    await CallbackSensors.clearEvents();
    setEvents([]);
  };

  if (phase === 'loading') {
    return (
      <View style={[styles.root, styles.center, { paddingTop: insets.top }]}>
        <StatusBar style="light" />
        <Logo size={36} />
        <ActivityIndicator color={colors.gold} style={{ marginTop: space(6) }} />
      </View>
    );
  }

  if (phase === 'auth') {
    return (
      <View style={[styles.root, { paddingTop: insets.top, paddingBottom: insets.bottom }]}>
        <StatusBar style="light" />
        <AuthScreen onAuthenticated={onAuthenticated} />
      </View>
    );
  }

  const inSetup = phase.startsWith('setup');

  let body;
  if (phase === 'setup-contacts') {
    body = (
      <>
        <Steps current={1} total={2} />
        <ContactsScreen
          kicker="konfiguracja"
          contacts={contacts}
          onSave={saveContact}
          onDelete={deleteContact}
          footer={
            <Button
              label="Dalej: słowa alarmowe"
              onPress={() => setPhase('setup-keywords')}
              style={styles.next}
            />
          }
        />
      </>
    );
  } else if (phase === 'setup-keywords') {
    body = (
      <>
        <Steps current={2} total={2} />
        <KeywordsScreen
          kicker="konfiguracja"
          keywords={keywords}
          onAdd={addKeyword}
          onDelete={deleteKeyword}
          footer={
            <View style={styles.next}>
              <Button
                label="Gotowe"
                onPress={async () => {
                  await markSetupDone();
                  setPhase('app');
                }}
              />
              <Button kind="quiet" label="Wróć do kontaktów" onPress={() => setPhase('setup-contacts')} />
            </View>
          }
        />
      </>
    );
  } else if (tab === 'contacts') {
    body = <ContactsScreen kicker="kontakty" contacts={contacts} onSave={saveContact} onDelete={deleteContact} />;
  } else if (tab === 'keywords') {
    body = <KeywordsScreen kicker="słowa" keywords={keywords} onAdd={addKeyword} onDelete={deleteKeyword} />;
  } else if (tab === 'sensors') {
    body = <SensorsScreen device={device} events={events} onRefresh={refreshDevice} onClear={clearEvents} />;
  } else {
    body = (
      <PanelScreen
        phone={profile ? profile.phoneNumber : undefined}
        contacts={contacts}
        keywords={keywords}
        device={device}
        onOpen={setTab}
        onLogout={logout}
        onSavePhone={savePhone}
      />
    );
  }

  return (
    <View style={[styles.root, { paddingTop: insets.top }]}>
      <StatusBar style="light" />
      <View style={styles.topBar}>
        <Logo size={20} />
        {inSetup ? (
          <Text style={styles.topHint}>pierwsze uruchomienie</Text>
        ) : (
          <Text style={styles.topHint} onPress={() => reload()}>
            odśwież
          </Text>
        )}
      </View>
      <ScrollView
        ref={scrollRef}
        contentContainerStyle={[styles.content, inSetup && { paddingBottom: space(16) + insets.bottom }]}
        keyboardShouldPersistTaps="handled"
      >
        {loadError ? <Notice>{loadError}</Notice> : null}
        {body}
      </ScrollView>
      {inSetup ? null : (
        <View style={[styles.tabs, { paddingBottom: Math.max(insets.bottom, space(3)) }]}>
          {TABS.map((t) => {
            const active = t.id === tab;
            return (
              <Pressable key={t.id} onPress={() => setTab(t.id)} style={styles.tab}>
                <View style={[styles.tabMark, active && styles.tabMarkActive]} />
                <Text style={[styles.tabText, active && styles.tabTextActive]}>{t.label}</Text>
              </Pressable>
            );
          })}
        </View>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, backgroundColor: colors.bg },
  center: { alignItems: 'center', justifyContent: 'center' },
  topBar: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: space(6),
    paddingVertical: space(3.5),
    borderBottomWidth: 1,
    borderColor: colors.line,
  },
  topHint: { ...type.medium, fontSize: 14, color: colors.muted },
  content: { padding: space(6), paddingBottom: space(16) },
  next: { marginTop: space(8), gap: space(2) },
  tabs: {
    flexDirection: 'row',
    borderTopWidth: 1,
    borderColor: colors.line,
    backgroundColor: colors.bg,
  },
  tab: { flex: 1, alignItems: 'center', paddingBottom: space(2) },
  tabMark: { height: 3, width: 28, borderRadius: 2, marginBottom: space(3) },
  tabMarkActive: { backgroundColor: colors.gold },
  tabText: { ...type.medium, fontSize: 13, color: colors.muted },
  tabTextActive: { ...type.strong, color: colors.text },
});