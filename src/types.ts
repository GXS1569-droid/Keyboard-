export type IntervalUnit = 'SECONDS' | 'MINUTES' | 'HOURS';

export type AutomationStatus = 'Idle' | 'Running' | 'Paused' | 'Stopped' | 'Error';

export type ExecutionOutcome =
  | 'STAGE_PENDING'
  | 'PAUSED_BY_USER'
  | 'STOPPED_BY_USER'
  | 'EMERGENCY_STOPPED'
  | 'PERMISSION_MISSING'
  | 'TARGET_UNAVAILABLE';

export type MacroFlowTab =
  | 'dashboard'
  | 'automations'
  | 'keyboard'
  | 'history'
  | 'settings';

export interface TargetApplication {
  packageName: string;
  displayName: string;
  isChatGptDefault?: boolean;
}

export interface AutomationSchedule {
  initialDelayAmount: number;
  initialDelayUnit: IntervalUnit;
  repeatIntervalAmount: number;
  repeatIntervalUnit: IntervalUnit;
  maxRepetitions: number | null;
}

export interface AutomationProfile {
  id: string;
  name: string;
  textToPaste: string;
  targetApplication: TargetApplication;
  schedule: AutomationSchedule;
  autoSubmit: boolean;
}

export interface AutomationExecution {
  id: string;
  timestampEpochMs: number;
  profileId: string;
  profileName: string;
  targetPackageName: string;
  outcome: ExecutionOutcome;
  message: string;
}

export interface RuntimeAutomationState {
  status: AutomationStatus;
  selectedProfileId: string;
  nextExecutionEpochMs: number | null;
  remainingMillisOnPause: number | null;
  completedRepetitions: number;
  lastError: string | null;
}

export interface SimulatedPermissions {
  isTargetAppInstalled: boolean;
  isAccessibilityServiceEnabled: boolean;
  isCustomKeyboardEnabled: boolean;
  areNotificationsAllowed: boolean;
}
