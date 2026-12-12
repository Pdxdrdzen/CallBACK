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
};

type CallbackSensorsEvents = {
  onSensorEvent(event: SensorEvent): void;
};

declare class CallbackSensorsNativeModule extends NativeModule<CallbackSensorsEvents> {
  getStatus(): SensorStatus;
  getRecentEvents(): Promise<SensorEvent[]>;
  clearEvents(): Promise<void>;
  requestCallScreeningRole(): boolean;
}

export default requireNativeModule<CallbackSensorsNativeModule>('CallbackSensors');
