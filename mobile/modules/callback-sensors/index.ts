import { NativeModule, requireNativeModule } from 'expo';

// P0-2: źródła A (SMS), B (stan połączenia + rejestr połączeń), C (Call Screening).
export type SensorEventKind = 'SMS' | 'CALL' | 'CALL_STATE' | 'CALL_LOG';

export type SensorEventSource =
  | 'SMS_RECEIVED_BROADCAST'
  | 'PHONE_STATE_BROADCAST'
  | 'CALL_SCREENING_SERVICE'
  | 'CALL_LOG';

/** Typ połączenia z rejestru (extras.callType przy kind = 'CALL_LOG'). */
export type CallLogType = 'INCOMING' | 'OUTGOING' | 'MISSED' | 'REJECTED' | 'BLOCKED' | 'VOICEMAIL' | string;

export type SensorEvent = {
  id: string;
  timestamp: number;
  kind: SensorEventKind;
  source: SensorEventSource;
  sender: string | null;
  content: string | null;
  extras: Record<string, unknown>;
};

export type SensorStatus = {
  sdkInt: number;
  manufacturer: string;
  model: string;
  defaultSmsPackage: string | null;
  receiveSms: boolean;
  readPhoneState: boolean;
  readCallLog: boolean;
  callScreeningRoleAvailable: boolean | null;
  callScreeningRoleHeld: boolean | null;
  // P1-15
  notificationsEnabled: boolean;
  criticalChannelEnabled: boolean;
  criticalBypassDnd: boolean;
  ignoringBatteryOptimizations: boolean;
  isMiui: boolean;
  autostartConfirmed: boolean;
};

/** Stan wysyłki zdarzeń na serwer (P1-10). */
export type UploadStatus = {
  pending: number;
  loggedIn: boolean;
  lastSentAt: number | null;
  lastSent: string | null;
  lastErrorAt: number | null;
  lastError: string | null;
};

type CallbackSensorsEvents = {
  onSensorEvent(event: SensorEvent): void;
};

declare class CallbackSensorsNativeModule extends NativeModule<CallbackSensorsEvents> {
  getStatus(): SensorStatus;
  getRecentEvents(): Promise<SensorEvent[]>;
  clearEvents(): Promise<void>;
  requestCallScreeningRole(): boolean;

  // P1-10: tokeny trzyma moduł natywny (jedno miejsce odświeżania refresh tokenu).
  setSession(baseUrl: string, accessToken: string, refreshToken: string, expiresIn: number): Promise<void>;
  /** Ważny access token albo null (brak sesji / refresh odrzucony). Odrzuca przy braku sieci. */
  getAccessToken(rejectedToken: string | null): Promise<string | null>;
  /** Usuwa sesję i bufor zdarzeń; zwraca refresh token do unieważnienia na serwerze. */
  clearSession(): Promise<string | null>;
  hasSession(): boolean;
  getUploadStatus(): UploadStatus;
  flushUploads(): void;

  // P1-12
  /** Kopia kontaktów na telefonie (imię w powiadomieniu, rola dla alarmu bez internetu). */
  setContacts(contacts: { name: string; phoneNumber: string; priorityRole: string }[]): void;
  /** Pobiera otwarte przypomnienia z serwera i odświeża powiadomienia. */
  syncReminders(): void;

  // P1-15
  /** Otwiera ekran ustawień: notifications | criticalChannel | battery | autostart | app. */
  openSettings(kind: string): boolean;
  /** Autostartu MIUI nie da się odczytać – użytkownik potwierdza sam. */
  setAutostartConfirmed(confirmed: boolean): void;

  // P1-11
  /** Reguły z serwera -> kanały powiadomień Androida. */
  setNotificationRules(rules: { level: string; sound: string; vibration: string; overrideDnd: boolean }[]): void;
  /** Próbne powiadomienie na kanale poziomu. */
  previewNotification(level: string): void;
}

export default requireNativeModule<CallbackSensorsNativeModule>('CallbackSensors');
