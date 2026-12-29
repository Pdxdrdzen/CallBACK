import { StatusBar } from 'expo-status-bar';
import { useCallback, useEffect, useRef, useState } from 'react';
import { ActivityIndicator, AppState, Pressable, RefreshControl, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaProvider, useSafeAreaInsets } from 'react-native-safe-area-context';
import CallbackSensors from './modules/callback-sensors';
import { api, hasSession, onSessionExpired } from './src/api';
import { isSetupDone, markSetupDone, migrateLegacyTokens } from './src/session';
import { colors, space, type } from './src/theme';
import { Button, Icon, Logo, Notice, Steps } from './src/ui';
import { useBack } from './src/useBack';
import { DEV_TOOLS } from './src/config';
import AuthScreen from './src/screens/AuthScreen';
import ContactsScreen from './src/screens/ContactsScreen';
import KeywordsScreen from './src/screens/KeywordsScreen';
import HomeScreen from './src/screens/HomeScreen';
import SettingsScreen, { HelpScreen, ProfileScreen } from './src/screens/SettingsScreen';
import SetupScreen from './src/screens/SetupScreen';
import DevEventsScreen from './src/screens/DevEventsScreen';
import RemindersSection from './src/screens/RemindersSection';
import NotificationsScreen from './src/screens/NotificationsScreen';

const TABS = [
  { id: 'home', label: 'Start', icon: 'home' },
  { id: 'contacts', label: 'Kontakty', icon: 'users' },
  { id: 'keywords', label: 'Słowa', icon: 'message-square' },
  { id: 'settings', label: 'Ustawienia', icon: 'settings' },
];

const SETTINGS_PAGES = ['notifications', 'setup', 'profile', 'help', 'events'];
const REMINDERS_REFRESH_MS = 15000;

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
  const [tab, setTab] = useState('home');
  const [contacts, setContacts] = useState([]);
  const [keywords, setKeywords] = useState([]);
  const [profile, setProfile] = useState(null);
  const [loadError, setLoadError] = useState(null);
  const [loaded, setLoaded] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const [device, setDevice] = useState(null);
  const [events, setEvents] = useState([]);
  const [upload, setUpload] = useState(null);
  const [reminders, setReminders] = useState([]);
  const [helpOpen, setHelpOpen] = useState(false);
  const [reachedAt, setReachedAt] = useState(0);
  const [rules, setRules] = useState([]);
  const scrollRef = useRef(null);

  // Koniec sesji: wylogowanie albo refresh token odrzucony przez serwer (P1-9).
  const resetToAuth = useCallback(() => {
    setContacts([]);
    setKeywords([]);
    setProfile(null);
    setReminders([]);
    setRules([]);
    setLoaded(false);
    setLoadError(null);
    setTab('home');
    setHelpOpen(false);
    setPhase('auth');
  }, []);

  const logout = useCallback(async () => {
    await api.logout();
    resetToAuth();
  }, [resetToAuth]);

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
      setLoaded(true);
      setReachedAt(Date.now());
      // P1-12: imiona w powiadomieniach i role do alarmu bez internetu (P1-13) – kopia na telefonie.
      CallbackSensors.setContacts(c.map(({ name, phoneNumber, priorityRole }) => ({ name, phoneNumber, priorityRole })));
    } catch (e) {
      if (!e.unauthorized) setLoadError(e.message);
    }
  }, []);

  const refreshReminders = useCallback(async () => {
    try {
      const list = await api.reminders();
      setReminders(list.filter((x) => x.status === 'OPEN'));
      setReachedAt(Date.now());
    } catch {}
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
      timer = setTimeout(() => {
        setUpload(CallbackSensors.getUploadStatus());
        if (hasSession()) refreshReminders();
      }, 3000);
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
    if (phase !== 'app' || !loaded) return undefined;
    const timer = setInterval(() => {
      if (AppState.currentState === 'active') refreshReminders();
    }, REMINDERS_REFRESH_MS);
    return () => clearInterval(timer);
  }, [phase, loaded, refreshReminders]);

  const scrollTop = useCallback(() => scrollRef.current?.scrollTo({ y: 0, animated: false }), []);
  useEffect(scrollTop, [tab, phase, helpOpen]);

  const backToSettings = useCallback(() => setTab('settings'), []);
  useBack(phase === 'app' && SETTINGS_PAGES.includes(tab), backToSettings);

  const openHelp = useCallback(() => setHelpOpen(true), []);
  const closeHelp = useCallback(() => setHelpOpen(false), []);
  useBack(helpOpen, closeHelp);
  const uploadState = upload?.lastErrorAt < reachedAt ? { ...upload, lastError: null } : upload;

  const pullRefresh = async () => {
    setRefreshing(true);
    await Promise.all([reload(), refreshDevice()]);
    setRefreshing(false);
  };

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
  const saveProfile = async (values) => {
    setProfile(await guard(() => api.updateMe(values)));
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
        <StatusBar style="dark" />
        <Logo size={40} />
        <ActivityIndicator color={colors.brand} style={{ marginTop: space(6) }} />
      </View>
    );
  }

  if (phase === 'auth') {
    return (
      <View style={[styles.root, { paddingTop: insets.top, paddingBottom: insets.bottom }]}>
        <StatusBar style="dark" />
        <AuthScreen onAuthenticated={onAuthenticated} />
      </View>
    );
  }

  const inSetup = phase.startsWith('setup');

  let body;
  if (helpOpen) {
    body = <HelpScreen onBack={closeHelp} />;
  } else if (phase === 'setup-contacts') {
    body = (
      <>
        <Steps current={1} total={2} />
        <ContactsScreen
          contacts={contacts}
          onSave={saveContact}
          onDelete={deleteContact}
          onEditing={scrollTop}
          onHelp={openHelp}
          footer={
            <Button
              label={contacts.length > 0 ? 'Dalej' : 'Pomiń na razie'}
              kind={contacts.length > 0 ? 'primary' : 'quiet'}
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
          keywords={keywords}
          onAdd={addKeyword}
          onDelete={deleteKeyword}
          onEditing={scrollTop}
          onHelp={openHelp}
          footer={
            <View style={styles.next}>
              <Button
                label={keywords.length > 0 ? 'Gotowe' : 'Pomiń na razie'}
                kind={keywords.length > 0 ? 'primary' : 'quiet'}
                onPress={async () => {
                  await markSetupDone();
                  setPhase('app');
                }}
              />
              <Button kind="quiet" label="Wróć" onPress={() => setPhase('setup-contacts')} />
            </View>
          }
        />
      </>
    );
  } else if (tab === 'contacts') {
    body = <ContactsScreen contacts={contacts} onSave={saveContact} onDelete={deleteContact} onEditing={scrollTop} onHelp={openHelp} />;
  } else if (tab === 'keywords') {
    body = <KeywordsScreen keywords={keywords} onAdd={addKeyword} onDelete={deleteKeyword} onEditing={scrollTop} onHelp={openHelp} />;
  } else if (tab === 'settings') {
    body = (
      <SettingsScreen profile={profile} device={device} upload={uploadState} onOpen={setTab} onLogout={logout} />
    );
  } else if (tab === 'notifications') {
    body = <NotificationsScreen rules={rules} onSave={saveRule} onReset={resetRule} onBack={backToSettings} />;
  } else if (tab === 'setup') {
    body = <SetupScreen device={device} upload={uploadState} onRefresh={refreshDevice} onBack={backToSettings} />;
  } else if (tab === 'profile') {
    body = <ProfileScreen profile={profile} onSave={saveProfile} onBack={backToSettings} />;
  } else if (tab === 'help') {
    body = <HelpScreen onBack={backToSettings} />;
  } else if (tab === 'events' && DEV_TOOLS) {
    body = (
      <DevEventsScreen events={events} upload={upload} onRefresh={refreshDevice} onClear={clearEvents} onBack={backToSettings} />
    );
  } else {
    body = (
      <HomeScreen
        reminders={reminders}
        reminderCards={<RemindersSection reminders={reminders} onAnswer={answerReminder} />}
        status={loadError ? 'error' : loaded ? 'ok' : 'loading'}
        firstName={profile?.firstName}
        phone={profile ? profile.phoneNumber : undefined}
        contacts={contacts}
        keywords={keywords}
        device={device}
        upload={uploadState}
        onOpen={setTab}
      />
    );
  }

  const activeTab = SETTINGS_PAGES.includes(tab) ? 'settings' : tab;

  return (
    <View style={[styles.root, { paddingTop: insets.top }]}>
      <StatusBar style="dark" />
      <ScrollView
        ref={scrollRef}
        contentContainerStyle={[styles.content, inSetup && { paddingBottom: space(16) + insets.bottom }]}
        keyboardShouldPersistTaps="handled"
        refreshControl={<RefreshControl refreshing={refreshing} onRefresh={pullRefresh} colors={[colors.brand]} />}
      >
        <Notice action="Spróbuj ponownie" onAction={pullRefresh}>
          {loadError}
        </Notice>
        {body}
      </ScrollView>
      {inSetup ? null : (
        <View style={[styles.tabs, { paddingBottom: Math.max(insets.bottom, space(3)) }]}>
          {TABS.map((t) => {
            const active = t.id === activeTab;
            return (
              <Pressable
                key={t.id}
                accessibilityRole="tab"
                accessibilityState={{ selected: active }}
                onPress={() => {
                  setHelpOpen(false);
                  setTab(t.id);
                }}
                style={styles.tab}
              >
                <Icon name={t.icon} size={24} color={active ? colors.brand : colors.textSoft} />
                <Text maxFontSizeMultiplier={1.2} style={[styles.tabText, active && styles.tabTextActive]}>{t.label}</Text>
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
  content: { padding: space(5), paddingBottom: space(10) },
  next: { marginTop: space(6), gap: space(2) },
  tabs: {
    flexDirection: 'row',
    borderTopWidth: 1,
    borderColor: colors.line,
    backgroundColor: colors.card,
  },
  tab: { flex: 1, minHeight: 60, alignItems: 'center', justifyContent: 'center', gap: 2, paddingTop: space(2) },
  tabText: { ...type.small },
  tabTextActive: { fontWeight: '700', color: colors.brand },
});
