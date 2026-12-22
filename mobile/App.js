import { StatusBar } from 'expo-status-bar';
import { useCallback, useEffect, useRef, useState } from 'react';
import { ActivityIndicator, AppState, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaProvider, useSafeAreaInsets } from 'react-native-safe-area-context';
import CallbackSensors from './modules/callback-sensors';
import { api, hasSession, onSessionExpired } from './src/api';
import { isSetupDone, markSetupDone, migrateLegacyTokens } from './src/session';
import { colors, space, type } from './src/theme';
import { Button, Logo, Notice, Steps } from './src/ui';
import AuthScreen from './src/screens/AuthScreen';
import ContactsScreen from './src/screens/ContactsScreen';
import KeywordsScreen from './src/screens/KeywordsScreen';
import PanelScreen from './src/screens/PanelScreen';
import SensorsScreen from './src/screens/SensorsScreen';
import RemindersSection from './src/screens/RemindersSection';
import NotificationsScreen from './src/screens/NotificationsScreen';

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
  const [tab, setTab] = useState('panel');
  const [contacts, setContacts] = useState([]);
  const [keywords, setKeywords] = useState([]);
  const [profile, setProfile] = useState(null);
  const [loadError, setLoadError] = useState(null);
  const [device, setDevice] = useState(null);
  const [events, setEvents] = useState([]);
  const [upload, setUpload] = useState(null);
  const [reminders, setReminders] = useState([]);
  const [rules, setRules] = useState([]);
  const scrollRef = useRef(null);

  // Koniec sesji: wylogowanie albo refresh token odrzucony przez serwer (P1-9).
  const resetToAuth = useCallback(() => {
    setContacts([]);
    setKeywords([]);
    setProfile(null);
    setReminders([]);
    setRules([]);
    setTab('panel');
    setPhase('auth');
  }, []);

  const logout = useCallback(async () => {
    await api.logout();
    setContacts([]);
    setKeywords([]);
    setProfile(null);
    setTab('panel');
    setPhase('auth');
  }, []);

  // Klient API sam odświeża access token; nieważny refresh token kończy sesję przez onSessionExpired.
  const guard = useCallback(async (action) => action(), []);

  const reload = useCallback(async () => {
    setLoadError(null);
    try {
      const [c, k, me, r, nr] = await Promise.all([
        api.contacts(),
        api.keywords(),
        api.me(),
        api.reminders(),
        api.notificationRules(),
      ]);
      applyRules(nr);
      setContacts(c);
      setKeywords(k);
      setProfile(me);
      setReminders(r.filter((x) => x.status === 'OPEN'));
      // P1-12: imiona w powiadomieniach i role do alarmu bez internetu (P1-13) – kopia na telefonie.
      CallbackSensors.setContacts(c.map(({ name, phoneNumber, priorityRole }) => ({ name, phoneNumber, priorityRole })));
    } catch (e) {
      if (!e.unauthorized) setLoadError(e.message);
    }
  }, []);

  const refreshDevice = useCallback(async () => {
    try {
      setDevice(CallbackSensors.getStatus());
      setEvents(await CallbackSensors.getRecentEvents());
      setUpload(CallbackSensors.getUploadStatus());
    } catch {
      setDevice(null);
    }
  }, []);

  useEffect(() => {
    onSessionExpired(resetToAuth);
    (async () => {
      await migrateLegacyTokens();
      if (!hasSession()) {
        setPhase('auth');
        return;
      }
      setPhase((await isSetupDone()) ? 'app' : 'setup-contacts');
      reload();
    })();
    refreshDevice();
    // Otwarcie aplikacji = dobra chwila, żeby wysłać zaległe zdarzenia bez czekania na kolejną próbę.
    CallbackSensors.flushUploads();
    CallbackSensors.syncReminders();
    let timer = null;
    const sub = CallbackSensors.addListener('onSensorEvent', (event) => {
      setEvents((prev) => [event, ...prev].slice(0, 200));
      // Wysyłka trwa chwilę – stan odświeżany z opóźnieniem.
      clearTimeout(timer);
      timer = setTimeout(() => setUpload(CallbackSensors.getUploadStatus()), 3000);
    });
    const appSub = AppState.addEventListener('change', (state) => {
      if (state === 'active') {
        CallbackSensors.flushUploads();
        CallbackSensors.syncReminders();
        refreshDevice();
        if (hasSession()) reload();
      }
    });
    return () => {
      clearTimeout(timer);
      sub.remove();
      appSub.remove();
    };
  }, []);

  useEffect(() => {
    scrollRef.current?.scrollTo({ y: 0, animated: false });
  }, [tab, phase]);

  const onAuthenticated = async (isNew) => {
    await reload();
    setPhase(isNew ? 'setup-contacts' : 'app');
    if (!isNew) await markSetupDone();
  };

  const saveContact = async (values, id) => {
    await guard(() => (id ? api.updateContact(id, values) : api.createContact(values)));
    await reload();
  };
  const deleteContact = async (id) => {
    await guard(() => api.deleteContact(id));
    await reload();
  };
  const addKeyword = async (word, level) => {
    await guard(() => api.createKeyword(word, level));
    await reload();
  };
  const deleteKeyword = async (id) => {
    await guard(() => api.deleteKeyword(id));
    await reload();
  };
  const savePhone = async (phoneNumber) => {
    setProfile(await guard(() => api.updateMe(phoneNumber)));
  };
  // P1-11: reguły z serwera -> stan ekranu i kanały Androida.
  const applyRules = (list) => {
    setRules(list);
    CallbackSensors.setNotificationRules(
      list.map(({ level, sound, vibration, overrideDnd }) => ({ level, sound, vibration, overrideDnd }))
    );
  };
  const saveRule = async (level, rule) => {
    const saved = await guard(() => api.updateNotificationRule(level, rule));
    applyRules(rules.map((r) => (r.level === level ? saved : r)));
  };
  const resetRule = async (level) => {
    const saved = await guard(() => api.resetNotificationRule(level));
    applyRules(rules.map((r) => (r.level === level ? saved : r)));
  };

  const answerReminder = async (id, answer) => {
    await guard(() => api.answerReminder(id, answer));
    CallbackSensors.syncReminders();
    await reload();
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
  } else if (tab === 'notifications') {
    body = <NotificationsScreen rules={rules} onSave={saveRule} onReset={resetRule} />;
  } else if (tab === 'sensors') {
    body = <SensorsScreen device={device} events={events} upload={upload} onRefresh={refreshDevice} onClear={clearEvents} />;
  } else {
    body = (
      <PanelScreen
        reminders={<RemindersSection reminders={reminders} onAnswer={answerReminder} />}
        upload={upload}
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