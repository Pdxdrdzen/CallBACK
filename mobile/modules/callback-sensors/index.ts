import { NativeModule, requireNativeModule } from 'expo';

export type SensorEventKind =
  | 'SMS'
  | 'CALL'
  | 'CALL_STATE'
  | 'EMERGENCY_ALERT'
  | 'SMS_NOTIFICATION'
  | 'CALL_NOTIFICATION'
  | 'OTHER';

export type SensorEventSource =
  | 'SMS_RECEIVED_BROADCAST'
  | 'PHONE_STATE_BROADCAST'
  | 'CALL_SCREENING_SERVICE'
  | 'CELL_BROADCAST_BROADCAST'
  | 'NOTIFICATION_LISTENER';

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
  notificationListenerEnabled: boolean;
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
  openNotificationListenerSettings(): void;
  requestCallScreeningRole(): boolean;
}

export default requireNativeModule<CallbackSensorsNativeModule>('CallbackSensors');
