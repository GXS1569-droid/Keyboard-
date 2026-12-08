import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  FolderGit2,
  History,
  Keyboard,
  LayoutDashboard,
  Pause,
  Play,
  Plus,
  RotateCcw,
  Settings,
  ShieldAlert,
  Square,
  Trash2,
  Zap,
} from 'lucide-react';
import { STAGE1_FILES, STAGE1_MODULES, STAGE_ROADMAP } from './data/stage1Files';
import {
  AutomationExecution,
  AutomationProfile,
  AutomationStatus,
  IntervalUnit,
  MacroFlowTab,
  RuntimeAutomationState,
  SimulatedPermissions,
} from './types';

const STORAGE_PROFILES = 'macroflow_stage1_profiles_v1';
const STORAGE_RUNTIME = 'macroflow_stage1_runtime_v1';
const STORAGE_HISTORY = 'macroflow_stage1_history_v1';
const STORAGE_DISCLOSURE = 'macroflow_stage1_disclosure_v1';
const STORAGE_PERMS = 'macroflow_stage1_perms_v1';

const DEFAULT_PROFILES: AutomationProfile[] = [
  {
    id: 'profile-chatgpt-continue',
    name: 'ChatGPT Continue Loop',
    textToPaste: 'Continue',
    targetApplication: {
      packageName: 'com.openai.chatgpt',
      displayName: 'ChatGPT',
      isChatGptDefault: true,
    },
    schedule: {
      initialDelayAmount: 30,
      initialDelayUnit: 'MINUTES',
      repeatIntervalAmount: 30,
      repeatIntervalUnit: 'MINUTES',
      maxRepetitions: 6,
    },
    autoSubmit: true,
  },
  {
    id: 'profile-chatgpt-summarize',
    name: 'ChatGPT Summary Check-In',
    textToPaste: 'Summarize progress so far and list the next 3 steps.',
    targetApplication: {
      packageName: 'com.openai.chatgpt',
      displayName: 'ChatGPT',
      isChatGptDefault: true,
    },
    schedule: {
      initialDelayAmount: 15,
      initialDelayUnit: 'MINUTES',
      repeatIntervalAmount: 45,
      repeatIntervalUnit: 'MINUTES',
      maxRepetitions: 4,
    },
    autoSubmit: false,
  },
];

const DEFAULT_RUNTIME: RuntimeAutomationState = {
  status: 'Idle',
  selectedProfileId: DEFAULT_PROFILES[0].id,
  nextExecutionEpochMs: null,
  remainingMillisOnPause: null,
  completedRepetitions: 0,
  lastError: null,
};

const DEFAULT_PERMS: SimulatedPermissions = {
  isTargetAppInstalled: true,
  isAccessibilityServiceEnabled: true,
  isCustomKeyboardEnabled: false,
  areNotificationsAllowed: true,
};

function intervalToMs(amount: number, unit: IntervalUnit): number {
  const mult = unit === 'SECONDS' ? 1000 : unit === 'MINUTES' ? 60_000 : 3_600_000;
  return Math.max(1, amount) * mult;
}

function unitLabel(unit: IntervalUnit): string {
  return unit === 'SECONDS' ? 'sec' : unit === 'MINUTES' ? 'min' : 'hr';
}

function formatCountdown(ms: number): string {
  const totalSec = Math.max(0, Math.floor(ms / 1000));
  const h = Math.floor(totalSec / 3600);
  const m = Math.floor((totalSec % 3600) / 60);
  const s = totalSec % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
}

function formatClock(epochMs: number): string {
  return new Date(epochMs).toLocaleTimeString([], {
    hour12: false,
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });
}

function loadJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    return raw ? (JSON.parse(raw) as T) : fallback;
  } catch {
    return fallback;
  }
}

export default function App() {
  const [profiles, setProfiles] = useState<AutomationProfile[]>(() =>
    loadJson(STORAGE_PROFILES, DEFAULT_PROFILES)
  );
  const [runtime, setRuntime] = useState<RuntimeAutomationState>(() =>
    loadJson(STORAGE_RUNTIME, DEFAULT_RUNTIME)
  );
  const [history, setHistory] = useState<AutomationExecution[]>(() =>
    loadJson(STORAGE_HISTORY, [])
  );
  const [disclosureAccepted, setDisclosureAccepted] = useState<boolean>(() =>
    loadJson(STORAGE_DISCLOSURE, false)
  );
  const [perms, setPerms] = useState<SimulatedPermissions>(() =>
    loadJson(STORAGE_PERMS, DEFAULT_PERMS)
  );

  const [activeTab, setActiveTab] = useState<MacroFlowTab>('dashboard');
  const [workbenchSection, setWorkbenchSection] = useState<'preview' | 'architecture' | 'files' | 'limits'>('preview');
  const [nowMs, setNowMs] = useState<number>(() => Date.now());
  const [bannerError, setBannerError] = useState<string | null>(null);
  const [showDisclosureModal, setShowDisclosureModal] = useState(false);
  const [showStartConfirmModal, setShowStartConfirmModal] = useState(false);

  // Profile modal states for Stage 1 persistence testing
  const [editingProfile, setEditingProfile] = useState<AutomationProfile | null>(null);
  const [showCreateProfileModal, setShowCreateProfileModal] = useState(false);
  const [pendingDeleteProfile, setPendingDeleteProfile] = useState<AutomationProfile | null>(null);
  const [showClearHistoryModal, setShowClearHistoryModal] = useState(false);
  const [formName, setFormName] = useState('');
  const [formText, setFormText] = useState('Continue');

  useEffect(() => {
    localStorage.setItem(STORAGE_PROFILES, JSON.stringify(profiles));
  }, [profiles]);

  useEffect(() => {
    localStorage.setItem(STORAGE_RUNTIME, JSON.stringify(runtime));
  }, [runtime]);

  useEffect(() => {
    localStorage.setItem(STORAGE_HISTORY, JSON.stringify(history));
  }, [history]);

  useEffect(() => {
    localStorage.setItem(STORAGE_DISCLOSURE, JSON.stringify(disclosureAccepted));
  }, [disclosureAccepted]);

  useEffect(() => {
    localStorage.setItem(STORAGE_PERMS, JSON.stringify(perms));
  }, [perms]);

  useEffect(() => {
    const id = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, []);

  const selectedProfile = useMemo(
    () => profiles.find((p) => p.id === runtime.selectedProfileId) ?? profiles[0] ?? null,
    [profiles, runtime.selectedProfileId]
  );

  const countdownText = useMemo(() => {
    if (runtime.status === 'Running' && runtime.nextExecutionEpochMs != null) {
      return formatCountdown(runtime.nextExecutionEpochMs - nowMs);
    }
    if (runtime.status === 'Paused' && runtime.remainingMillisOnPause != null) {
      return formatCountdown(runtime.remainingMillisOnPause);
    }
    return '--:--:--';
  }, [runtime, nowMs]);

  const canStart =
    selectedProfile !== null && runtime.status !== 'Running' && runtime.status !== 'Paused';
  const canPause = runtime.status === 'Running';
  const canResume = runtime.status === 'Paused';
  const canStop = runtime.status === 'Running' || runtime.status === 'Paused';

  const appendLog = (entry: Omit<AutomationExecution, 'id' | 'timestampEpochMs'>) => {
    setHistory((prev) => [
      {
        ...entry,
        id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
        timestampEpochMs: Date.now(),
      },
      ...prev.slice(0, 49),
    ]);
  };

  const handleStartClick = () => {
    if (!selectedProfile) return;
    setBannerError(null);

    if (!perms.isTargetAppInstalled) {
      const msg = `Target app (${selectedProfile.targetApplication.displayName} / ${selectedProfile.targetApplication.packageName}) is not installed on this device.`;
      setBannerError(msg);
      appendLog({
        profileId: selectedProfile.id,
        profileName: selectedProfile.name,
        targetPackageName: selectedProfile.targetApplication.packageName,
        outcome: 'TARGET_UNAVAILABLE',
        message: `Start blocked: ${selectedProfile.targetApplication.displayName} is unavailable.`,
      });
      return;
    }

    if (!disclosureAccepted) {
      setShowDisclosureModal(true);
      return;
    }

    if (!perms.isAccessibilityServiceEnabled) {
      const msg =
        'Accessibility permission is disabled. Enable MacroFlow in Android Accessibility Settings before live text dispatch (Stage 4+).';
      setBannerError(msg);
      appendLog({
        profileId: selectedProfile.id,
        profileName: selectedProfile.name,
        targetPackageName: selectedProfile.targetApplication.packageName,
        outcome: 'PERMISSION_MISSING',
        message: 'Accessibility permission required before starting live automation.',
      });
      return;
    }

    setShowStartConfirmModal(true);
  };

  const handleConfirmStart = () => {
    if (!selectedProfile) return;
    setShowStartConfirmModal(false);
    const delayMs = intervalToMs(
      selectedProfile.schedule.initialDelayAmount,
      selectedProfile.schedule.initialDelayUnit
    );
    setRuntime({
      status: 'Running',
      selectedProfileId: selectedProfile.id,
      nextExecutionEpochMs: Date.now() + delayMs,
      remainingMillisOnPause: null,
      completedRepetitions: 0,
      lastError: null,
    });
    appendLog({
      profileId: selectedProfile.id,
      profileName: selectedProfile.name,
      targetPackageName: selectedProfile.targetApplication.packageName,
      outcome: 'STAGE_PENDING',
      message: `Countdown armed for ${selectedProfile.schedule.initialDelayAmount} ${unitLabel(
        selectedProfile.schedule.initialDelayUnit
      )}. Foreground scheduler & Accessibility dispatch activate in Stages 3–5.`,
    });
  };

  const handlePause = () => {
    if (!canPause) return;
    const remaining =
      runtime.nextExecutionEpochMs != null
        ? Math.max(0, runtime.nextExecutionEpochMs - Date.now())
        : 0;
    setRuntime((prev) => ({
      ...prev,
      status: 'Paused',
      nextExecutionEpochMs: null,
      remainingMillisOnPause: remaining,
    }));
    appendLog({
      profileId: selectedProfile?.id ?? '',
      profileName: selectedProfile?.name ?? 'Active Profile',
      targetPackageName: selectedProfile?.targetApplication.packageName ?? 'com.openai.chatgpt',
      outcome: 'PAUSED_BY_USER',
      message: 'Automation paused by user.',
    });
  };

  const handleResume = () => {
    if (!canResume) return;
    const remaining = runtime.remainingMillisOnPause ?? 60_000;
    setRuntime((prev) => ({
      ...prev,
      status: 'Running',
      nextExecutionEpochMs: Date.now() + remaining,
      remainingMillisOnPause: null,
      lastError: null,
    }));
  };

  const handleStop = (isEmergency: boolean) => {
    setBannerError(null);
    setShowStartConfirmModal(false);
    setRuntime((prev) => ({
      ...prev,
      status: 'Stopped',
      nextExecutionEpochMs: null,
      remainingMillisOnPause: null,
    }));
    appendLog({
      profileId: selectedProfile?.id ?? '',
      profileName: selectedProfile?.name ?? 'Active Profile',
      targetPackageName: selectedProfile?.targetApplication.packageName ?? 'com.openai.chatgpt',
      outcome: isEmergency ? 'EMERGENCY_STOPPED' : 'STOPPED_BY_USER',
      message: isEmergency
        ? 'Emergency stop activated. Pending timer cleared.'
        : 'Automation stopped by user.',
    });
  };

  const handleSaveProfile = () => {
    if (!formName.trim() || !formText.trim()) return;
    if (editingProfile) {
      setProfiles((prev) =>
        prev.map((p) =>
          p.id === editingProfile.id
            ? { ...p, name: formName.trim(), textToPaste: formText }
            : p
        )
      );
      setEditingProfile(null);
    } else {
      const created: AutomationProfile = {
        id: `profile-${Date.now()}`,
        name: formName.trim(),
        textToPaste: formText,
        targetApplication: {
          packageName: 'com.openai.chatgpt',
          displayName: 'ChatGPT',
          isChatGptDefault: true,
        },
        schedule: {
          initialDelayAmount: 30,
          initialDelayUnit: 'MINUTES',
          repeatIntervalAmount: 30,
          repeatIntervalUnit: 'MINUTES',
          maxRepetitions: 6,
        },
        autoSubmit: true,
      };
      setProfiles((prev) => [...prev, created]);
      setRuntime((prev) => ({ ...prev, selectedProfileId: created.id }));
      setShowCreateProfileModal(false);
    }
  };

  const handleConfirmDeleteProfile = () => {
    if (!pendingDeleteProfile) return;
    const targetId = pendingDeleteProfile.id;
    const remaining = profiles.filter((p) => p.id !== targetId);
    setProfiles(remaining);
    if (runtime.selectedProfileId === targetId) {
      setRuntime((prev) => ({
        ...prev,
        selectedProfileId: remaining[0]?.id ?? '',
        status: remaining.length === 0 ? 'Idle' : prev.status,
        nextExecutionEpochMs: remaining.length === 0 ? null : prev.nextExecutionEpochMs,
      }));
    }
    setPendingDeleteProfile(null);
  };

  const statusTextColor =
    runtime.status === 'Running'
      ? 'text-emerald-400'
      : runtime.status === 'Paused'
        ? 'text-amber-400'
        : runtime.status === 'Error'
          ? 'text-red-400'
          : 'text-slate-400';

  return (
    <div className="min-h-screen bg-[#0B0F17] text-slate-100 flex flex-col">
      {/* Top Bar Contract: 3 zones separated by gap-8 */}
      <header className="sticky top-0 z-30 bg-[#121824]/95 backdrop-blur border-b border-[#283449]">
        <div className="max-w-[1360px] mx-auto px-6 h-16 flex items-center justify-between gap-8">
          <a
            href="#top"
            className="font-display text-lg font-bold tracking-tight text-slate-100 whitespace-nowrap shrink-0"
          >
            MacroFlow
          </a>

          <nav className="hidden md:flex items-center gap-7 text-sm font-medium text-slate-400">
            <button
              type="button"
              onClick={() => setWorkbenchSection('preview')}
              className={`hover:text-slate-100 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                workbenchSection === 'preview' ? 'text-slate-100 underline underline-offset-4' : ''
              }`}
            >
              Stage 1 Dashboard
            </button>
            <button
              type="button"
              onClick={() => setWorkbenchSection('architecture')}
              className={`hover:text-slate-100 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                workbenchSection === 'architecture' ? 'text-slate-100 underline underline-offset-4' : ''
              }`}
            >
              Architecture
            </button>
            <button
              type="button"
              onClick={() => setWorkbenchSection('files')}
              className={`hover:text-slate-100 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                workbenchSection === 'files' ? 'text-slate-100 underline underline-offset-4' : ''
              }`}
            >
              Kotlin Files
            </button>
            <button
              type="button"
              onClick={() => setWorkbenchSection('limits')}
              className={`hover:text-slate-100 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                workbenchSection === 'limits' ? 'text-slate-100 underline underline-offset-4' : ''
              }`}
            >
              Safety &amp; Limits
            </button>
          </nav>

          <div className="flex items-center shrink-0">
            <button
              type="button"
              onClick={() => setWorkbenchSection(workbenchSection === 'files' ? 'preview' : 'files')}
              className="px-4 py-2 text-xs font-semibold text-[#0B0F17] bg-[#4F8CFF] rounded-lg hover:bg-[#6ca0ff] transition-colors whitespace-nowrap shrink-0 cursor-pointer"
            >
              {workbenchSection === 'files' ? 'Back to Preview' : 'Inspect Kotlin Files'}
            </button>
          </div>
        </div>
      </header>

      <main className="flex-1 max-w-[1360px] w-full mx-auto px-6 py-8">
        <div className="mb-8 flex flex-col lg:flex-row lg:items-end lg:justify-between gap-4">
          <div>
            <p className="text-xs font-mono text-[#4F8CFF] mb-1">
              Stage 1 · Project Foundation &amp; Dashboard
            </p>
            <h1 className="font-display text-2xl sm:text-3xl font-semibold text-slate-100">
              MacroFlow Android Automation Keyboard
            </h1>
            <p className="text-sm text-slate-400 mt-1 max-w-2xl">
              Interactive Stage 1 Kotlin/Compose preview alongside the modular Android Gradle codebase.
              Test pre-start safety checks, DataStore-backed profile persistence, and countdown controls below.
            </p>
          </div>
          <div className="text-xs text-slate-400 font-mono">
            Kotlin 2.1 · Jetpack Compose · Material 3 · DataStore
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
          {/* Left Column: Interactive Android Device Preview */}
          <section className="lg:col-span-5 flex justify-center">
            <div className="w-full max-w-[400px] bg-[#0B0F17] border border-[#283449] rounded-3xl overflow-hidden shadow-2xl flex flex-col min-h-[700px]">
              {/* Android TopAppBar */}
              <div className="bg-[#121824] px-4 py-3.5 border-b border-[#283449] flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Zap className="w-5 h-5 text-[#4F8CFF]" />
                  <span className="font-display font-semibold text-base text-slate-100">
                    MacroFlow
                  </span>
                </div>
                <div className="flex items-center gap-3">
                  <span className={`font-mono text-xs font-medium ${statusTextColor}`}>
                    {runtime.status}
                  </span>
                  <button
                    type="button"
                    aria-label="Settings shortcut"
                    onClick={() => setActiveTab('settings')}
                    className="p-1.5 rounded-lg text-slate-300 hover:bg-[#192233] cursor-pointer"
                  >
                    <Settings className="w-4 h-4" />
                  </button>
                </div>
              </div>

              {/* Android Screen Viewport */}
              <div className="flex-1 p-4 space-y-4 overflow-y-auto max-h-[580px]">
                {activeTab === 'dashboard' && (
                  <>
                    <button
                      type="button"
                      onClick={() => handleStop(true)}
                      className={`w-full py-3 px-4 rounded-xl font-semibold text-sm flex items-center justify-center gap-2 transition-colors cursor-pointer ${
                        canStop
                          ? 'bg-red-500 text-white hover:bg-red-600'
                          : 'bg-[#45161B] text-red-200 hover:bg-[#5c1d24]'
                      }`}
                    >
                      <ShieldAlert className="w-4 h-4" />
                      <span>
                        {canStop ? 'EMERGENCY STOP' : 'EMERGENCY STOP (STANDBY)'}
                      </span>
                    </button>

                    {bannerError && (
                      <div className="bg-[#45161B] border border-red-500/50 rounded-xl p-3 flex items-start justify-between gap-2 text-xs text-red-200">
                        <span>{bannerError}</span>
                        <button
                          type="button"
                          onClick={() => setBannerError(null)}
                          className="text-red-100 underline shrink-0 cursor-pointer"
                        >
                          Dismiss
                        </button>
                      </div>
                    )}

                    {/* Profile Switcher */}
                    {profiles.length > 0 && (
                      <div className="flex items-center gap-2 overflow-x-auto pb-1">
                        {profiles.map((p) => (
                          <button
                            key={p.id}
                            type="button"
                            onClick={() =>
                              setRuntime((prev) => ({ ...prev, selectedProfileId: p.id }))
                            }
                            className={`px-3 py-1.5 rounded-lg text-xs font-medium whitespace-nowrap shrink-0 border transition-colors cursor-pointer ${
                              selectedProfile?.id === p.id
                                ? 'bg-[#172C4D] border-[#4F8CFF] text-[#D6E4FF]'
                                : 'bg-[#121824] border-[#283449] text-slate-300 hover:border-slate-500'
                            }`}
                          >
                            {p.name}
                          </button>
                        ))}
                      </div>
                    )}

                    {/* Automation Status Card */}
                    <div className="bg-[#121824] border border-[#283449] rounded-xl p-4 space-y-3">
                      <div className="flex items-start justify-between gap-3">
                        <div>
                          <div className="text-xs text-slate-400">Automation Status</div>
                          <div className={`text-lg font-semibold ${statusTextColor}`}>
                            {runtime.status}
                          </div>
                        </div>
                        <div className="text-right">
                          <div className="text-xs text-slate-400">Next Execution</div>
                          <div className="font-mono text-xl font-semibold tabular-nums text-slate-100">
                            {countdownText}
                          </div>
                        </div>
                      </div>

                      <div className="border-t border-[#283449] pt-3 space-y-1">
                        {selectedProfile ? (
                          <>
                            <div className="text-sm font-medium text-slate-100">
                              Profile: {selectedProfile.name}
                            </div>
                            <div className="text-xs text-slate-400">
                              Target: {selectedProfile.targetApplication.displayName} ·{' '}
                              <span className="font-mono">
                                {selectedProfile.targetApplication.packageName}
                              </span>
                            </div>
                            <div className="text-xs font-mono text-slate-300">
                              Text: &quot;{selectedProfile.textToPaste}&quot;
                            </div>
                            <div className="text-xs text-slate-400">
                              Repeat: every {selectedProfile.schedule.repeatIntervalAmount}{' '}
                              {unitLabel(selectedProfile.schedule.repeatIntervalUnit)} · Limit:{' '}
                              {selectedProfile.schedule.maxRepetitions ?? 'Unlimited'}
                            </div>
                          </>
                        ) : (
                          <div className="space-y-2">
                            <div className="text-sm font-medium text-slate-200">
                              No automation profiles saved
                            </div>
                            <button
                              type="button"
                              onClick={() => {
                                setProfiles(DEFAULT_PROFILES);
                                setRuntime((prev) => ({
                                  ...prev,
                                  selectedProfileId: DEFAULT_PROFILES[0].id,
                                }));
                              }}
                              className="px-3 py-1.5 text-xs font-medium border border-[#283449] rounded-lg text-slate-200 hover:bg-[#192233] cursor-pointer"
                            >
                              Restore Default Profile
                            </button>
                          </div>
                        )}
                      </div>

                      <div className="grid grid-cols-3 gap-2 pt-1">
                        {canResume ? (
                          <button
                            type="button"
                            onClick={handleResume}
                            className="py-2 px-3 rounded-lg bg-[#4F8CFF] text-[#0B0F17] text-xs font-semibold flex items-center justify-center gap-1 cursor-pointer"
                          >
                            <Play className="w-3.5 h-3.5" />
                            <span>Resume</span>
                          </button>
                        ) : (
                          <button
                            type="button"
                            disabled={!canStart}
                            onClick={handleStartClick}
                            className="py-2 px-3 rounded-lg bg-[#4F8CFF] text-[#0B0F17] text-xs font-semibold flex items-center justify-center gap-1 disabled:opacity-40 cursor-pointer disabled:cursor-not-allowed"
                          >
                            <Play className="w-3.5 h-3.5" />
                            <span>Start</span>
                          </button>
                        )}
                        <button
                          type="button"
                          disabled={!canPause}
                          onClick={handlePause}
                          className="py-2 px-3 rounded-lg border border-[#283449] text-slate-200 text-xs font-medium flex items-center justify-center gap-1 disabled:opacity-40 cursor-pointer disabled:cursor-not-allowed"
                        >
                          <Pause className="w-3.5 h-3.5" />
                          <span>Pause</span>
                        </button>
                        <button
                          type="button"
                          disabled={!canStop}
                          onClick={() => handleStop(false)}
                          className="py-2 px-3 rounded-lg border border-[#283449] text-slate-200 text-xs font-medium flex items-center justify-center gap-1 disabled:opacity-40 cursor-pointer disabled:cursor-not-allowed"
                        >
                          <Square className="w-3.5 h-3.5" />
                          <span>Stop</span>
                        </button>
                      </div>
                    </div>

                    {/* Simulated Android Readiness Card */}
                    <div className="bg-[#192233] border border-[#283449] rounded-xl p-4 space-y-2.5">
                      <div className="text-sm font-medium text-slate-100">
                        Android Readiness (Test Permission States)
                      </div>
                      {[
                        {
                          key: 'isTargetAppInstalled' as const,
                          label: 'ChatGPT Android App',
                          readyText: 'Installed',
                          missingText: 'Not Detected',
                        },
                        {
                          key: 'isAccessibilityServiceEnabled' as const,
                          label: 'Accessibility Service (Manual)',
                          readyText: 'Enabled',
                          missingText: 'Disabled',
                        },
                        {
                          key: 'isCustomKeyboardEnabled' as const,
                          label: 'MacroFlow Keyboard IME (Stage 6)',
                          readyText: 'Enabled',
                          missingText: 'Not Enabled',
                        },
                        {
                          key: 'areNotificationsAllowed' as const,
                          label: 'Ongoing Status Notifications',
                          readyText: 'Allowed',
                          missingText: 'Blocked',
                        },
                      ].map((row) => (
                        <div
                          key={row.key}
                          className="flex items-center justify-between gap-2 text-xs"
                        >
                          <div>
                            <div className="text-slate-200">{row.label}</div>
                            <div
                              className={
                                perms[row.key] ? 'text-emerald-400' : 'text-amber-400'
                              }
                            >
                              {perms[row.key] ? row.readyText : row.missingText}
                            </div>
                          </div>
                          <button
                            type="button"
                            onClick={() =>
                              setPerms((prev) => ({ ...prev, [row.key]: !prev[row.key] }))
                            }
                            className="px-2.5 py-1 rounded border border-[#283449] text-slate-300 hover:bg-[#121824] cursor-pointer"
                          >
                            Toggle
                          </button>
                        </div>
                      ))}
                    </div>

                    {/* Recent Execution History */}
                    <div className="space-y-2">
                      <h2 className="text-sm font-semibold text-slate-200">
                        Recent Execution History
                      </h2>
                      {history.length === 0 ? (
                        <div className="bg-[#121824] border border-[#283449] rounded-xl p-4 text-xs text-slate-400">
                          No executions recorded yet. Start, pause, or trigger a permission check to verify logging.
                        </div>
                      ) : (
                        history.slice(0, 5).map((entry) => (
                          <div
                            key={entry.id}
                            className="bg-[#121824] border border-[#283449] rounded-xl p-3 space-y-1"
                          >
                            <div className="flex items-center justify-between gap-2 text-xs">
                              <span className="font-medium text-slate-200 truncate">
                                {entry.profileName} · {entry.outcome}
                              </span>
                              <span className="font-mono text-slate-500 tabular-nums shrink-0">
                                {formatClock(entry.timestampEpochMs)}
                              </span>
                            </div>
                            <p className="text-xs text-slate-400">{entry.message}</p>
                          </div>
                        ))
                      )}
                    </div>
                  </>
                )}

                {activeTab === 'automations' && (
                  <div className="space-y-3">
                    <div className="flex items-center justify-between gap-2">
                      <div>
                        <h2 className="text-base font-semibold text-slate-100">
                          Saved Profiles
                        </h2>
                        <p className="text-xs text-slate-400">
                          Stage 1 persistence · Full editor in Stage 2
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => {
                          setFormName('');
                          setFormText('Continue');
                          setEditingProfile(null);
                          setShowCreateProfileModal(true);
                        }}
                        className="px-3 py-1.5 rounded-lg bg-[#4F8CFF] text-[#0B0F17] text-xs font-semibold flex items-center gap-1 cursor-pointer"
                      >
                        <Plus className="w-3.5 h-3.5" />
                        <span>New</span>
                      </button>
                    </div>

                    {profiles.length === 0 ? (
                      <div className="bg-[#121824] border border-[#283449] rounded-xl p-4 text-xs text-slate-400">
                        No saved profiles. Create one above to persist it locally.
                      </div>
                    ) : (
                      profiles.map((p) => {
                        const isSelected = p.id === selectedProfile?.id;
                        return (
                          <div
                            key={p.id}
                            className={`bg-[#121824] border rounded-xl p-3.5 space-y-2 ${
                              isSelected ? 'border-[#4F8CFF]' : 'border-[#283449]'
                            }`}
                          >
                            <div className="flex items-center justify-between gap-2">
                              <span className="text-sm font-medium text-slate-100">
                                {p.name}
                              </span>
                              <button
                                type="button"
                                aria-label="Delete profile"
                                onClick={() => setPendingDeleteProfile(p)}
                                className="p-1 text-slate-400 hover:text-red-400 cursor-pointer"
                              >
                                <Trash2 className="w-4 h-4" />
                              </button>
                            </div>
                            <div className="text-xs text-slate-400 font-mono truncate">
                              {p.targetApplication.displayName} · &quot;{p.textToPaste}&quot;
                            </div>
                            <div className="flex items-center gap-2 pt-1">
                              <button
                                type="button"
                                onClick={() =>
                                  setRuntime((prev) => ({
                                    ...prev,
                                    selectedProfileId: p.id,
                                  }))
                                }
                                className="px-2.5 py-1 rounded border border-[#283449] text-xs text-slate-200 hover:bg-[#192233] cursor-pointer"
                              >
                                {isSelected ? 'Selected' : 'Select'}
                              </button>
                              <button
                                type="button"
                                onClick={() => {
                                  setEditingProfile(p);
                                  setFormName(p.name);
                                  setFormText(p.textToPaste);
                                  setShowCreateProfileModal(true);
                                }}
                                className="px-2.5 py-1 rounded border border-[#283449] text-xs text-slate-200 hover:bg-[#192233] cursor-pointer"
                              >
                                Edit
                              </button>
                            </div>
                          </div>
                        );
                      })
                    )}
                  </div>
                )}

                {activeTab === 'keyboard' && (
                  <div className="bg-[#121824] border border-[#283449] rounded-xl p-4 space-y-2">
                    <div className="text-xs font-mono text-[#4F8CFF]">
                      Scheduled for Stage 6 (:core:keyboard)
                    </div>
                    <h2 className="text-lg font-semibold text-slate-100">
                      MacroFlow Keyboard
                    </h2>
                    <p className="text-xs text-slate-400 leading-relaxed">
                      Separate Android InputMethodService module providing standard typing, custom
                      macro buttons, saved text shortcuts, and Enter / Tab / Esc / Ctrl / Alt / arrow
                      keys. IME status: {perms.isCustomKeyboardEnabled ? 'Enabled' : 'Not Enabled'}.
                    </p>
                  </div>
                )}

                {activeTab === 'history' && (
                  <div className="space-y-3">
                    <div className="flex items-center justify-between">
                      <h2 className="text-base font-semibold text-slate-100">
                        Execution History
                      </h2>
                      {history.length > 0 && (
                        <button
                          type="button"
                          onClick={() => setShowClearHistoryModal(true)}
                          className="text-xs text-slate-400 hover:text-slate-100 cursor-pointer"
                        >
                          Clear
                        </button>
                      )}
                    </div>
                    {history.length === 0 ? (
                      <div className="bg-[#121824] border border-[#283449] rounded-xl p-4 text-xs text-slate-400">
                        No execution history recorded yet.
                      </div>
                    ) : (
                      history.map((entry) => (
                        <div
                          key={entry.id}
                          className="bg-[#121824] border border-[#283449] rounded-xl p-3 space-y-1"
                        >
                          <div className="flex items-center justify-between gap-2 text-xs">
                            <span className="font-medium text-slate-200 truncate">
                              {entry.profileName} · {entry.outcome}
                            </span>
                            <span className="font-mono text-slate-500 tabular-nums shrink-0">
                              {formatClock(entry.timestampEpochMs)}
                            </span>
                          </div>
                          <p className="text-xs text-slate-400">{entry.message}</p>
                        </div>
                      ))
                    )}
                  </div>
                )}

                {activeTab === 'settings' && (
                  <div className="space-y-3">
                    <h2 className="text-base font-semibold text-slate-100">
                      System Permissions &amp; Safety
                    </h2>
                    <p className="text-xs text-slate-400 leading-relaxed">
                      On Android devices, AccessibilityService and InputMethodService require explicit
                      user activation in Android System Settings.
                    </p>
                    <div className="bg-[#121824] border border-[#283449] rounded-xl p-3 space-y-2 text-xs">
                      <div className="flex items-center justify-between">
                        <span className="text-slate-200">Disclosure Accepted</span>
                        <button
                          type="button"
                          onClick={() => setDisclosureAccepted((v) => !v)}
                          className="px-2.5 py-1 rounded border border-[#283449] text-slate-300 cursor-pointer"
                        >
                          {disclosureAccepted ? 'Yes (Reset)' : 'No'}
                        </button>
                      </div>
                      <div className="flex items-center justify-between">
                        <span className="text-slate-200">Reset All Local Demo Data</span>
                        <button
                          type="button"
                          onClick={() => {
                            setProfiles(DEFAULT_PROFILES);
                            setRuntime(DEFAULT_RUNTIME);
                            setHistory([]);
                            setDisclosureAccepted(false);
                            setPerms(DEFAULT_PERMS);
                            setBannerError(null);
                          }}
                          className="px-2.5 py-1 rounded border border-[#283449] text-slate-300 flex items-center gap-1 cursor-pointer"
                        >
                          <RotateCcw className="w-3 h-3" />
                          <span>Reset</span>
                        </button>
                      </div>
                    </div>
                  </div>
                )}
              </div>

              {/* Android Bottom NavigationBar */}
              <nav className="bg-[#121824] border-t border-[#283449] grid grid-cols-5 px-1 py-2">
                {(
                  [
                    { id: 'dashboard', label: 'Dashboard', Icon: LayoutDashboard },
                    { id: 'automations', label: 'Automations', Icon: Zap },
                    { id: 'keyboard', label: 'Keyboard', Icon: Keyboard },
                    { id: 'history', label: 'History', Icon: History },
                    { id: 'settings', label: 'Settings', Icon: Settings },
                  ] as const
                ).map(({ id, label, Icon }) => {
                  const active = activeTab === id;
                  return (
                    <button
                      key={id}
                      type="button"
                      onClick={() => setActiveTab(id)}
                      className={`flex flex-col items-center gap-1 py-1 rounded-lg text-[11px] transition-colors cursor-pointer ${
                        active ? 'text-[#4F8CFF]' : 'text-slate-400 hover:text-slate-200'
                      }`}
                    >
                      <Icon className="w-4 h-4" />
                      <span className="truncate max-w-full">{label}</span>
                    </button>
                  );
                })}
              </nav>
            </div>
          </section>

          {/* Right Column: Architecture, Kotlin File Inventory & Safety Constraints */}
          <section className="lg:col-span-7 space-y-6">
            {/* Segmented Tab Bar */}
            <div className="inline-flex items-center gap-1 p-1 bg-[#121824] border border-[#283449] rounded-lg">
              {(
                [
                  { id: 'preview', label: 'Stage 1 Overview' },
                  { id: 'architecture', label: 'Module Architecture' },
                  { id: 'files', label: `Kotlin & Gradle Files (${STAGE1_FILES.length})` },
                  { id: 'limits', label: 'Permissions & Limits' },
                ] as const
              ).map((tab) => (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setWorkbenchSection(tab.id)}
                  className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    workbenchSection === tab.id
                      ? 'bg-[#192233] text-slate-100'
                      : 'text-slate-400 hover:text-slate-200'
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>

            {workbenchSection === 'preview' && (
              <div className="space-y-6">
                <div className="bg-[#121824] border border-[#283449] rounded-xl p-6 space-y-4">
                  <h2 className="font-display text-lg font-semibold text-slate-100">
                    Stage 1 Deliverables Implemented
                  </h2>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-sm">
                    <div className="space-y-1">
                      <div className="font-medium text-slate-200">Clean Multi-Module Kotlin Base</div>
                      <p className="text-xs text-slate-400 leading-relaxed">
                        Separated :app, :core:model, :core:datastore, :core:system, :core:automation,
                        :core:keyboard, and :core:accessibility Gradle modules.
                      </p>
                    </div>
                    <div className="space-y-1">
                      <div className="font-medium text-slate-200">DataStore Profile Persistence</div>
                      <p className="text-xs text-slate-400 leading-relaxed">
                        Save, load, update, delete (with confirmation), and select multiple automation
                        profiles alongside runtime state and execution history.
                      </p>
                    </div>
                    <div className="space-y-1">
                      <div className="font-medium text-slate-200">Dark Material 3 Dashboard</div>
                      <p className="text-xs text-slate-400 leading-relaxed">
                        Header with logo/status/settings shortcut, Status &amp; Countdown card,
                        Start/Pause/Resume/Stop states, Emergency Stop, and History.
                      </p>
                    </div>
                    <div className="space-y-1">
                      <div className="font-medium text-slate-200">Real System Inspection</div>
                      <p className="text-xs text-slate-400 leading-relaxed">
                        AndroidSystemInspector checks ChatGPT installation, AccessibilityService state,
                        IME keyboard state, and notification permissions.
                      </p>
                    </div>
                  </div>
                </div>

                <div className="bg-[#121824] border border-[#283449] rounded-xl p-6 space-y-3">
                  <h2 className="font-display text-lg font-semibold text-slate-100">
                    8-Stage Development Roadmap
                  </h2>
                  <div className="divide-y divide-[#283449]">
                    {STAGE_ROADMAP.map((item) => (
                      <div
                        key={item.stage}
                        className="py-2.5 flex items-center justify-between gap-4 text-sm"
                      >
                        <div className="flex items-center gap-3 min-w-0">
                          <span className="font-mono text-xs text-[#4F8CFF] shrink-0">
                            {item.stage}
                          </span>
                          <span className="text-slate-200 truncate">{item.title}</span>
                        </div>
                        <span
                          className={`text-xs font-mono shrink-0 ${
                            item.status === 'Implemented'
                              ? 'text-emerald-400'
                              : item.status === 'Next'
                                ? 'text-amber-400'
                                : 'text-slate-500'
                          }`}
                        >
                          {item.status}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            )}

            {workbenchSection === 'architecture' && (
              <div className="bg-[#121824] border border-[#283449] rounded-xl p-6 space-y-4">
                <h2 className="font-display text-lg font-semibold text-slate-100">
                  Separated MVVM &amp; Gradle Module Architecture
                </h2>
                <div className="divide-y divide-[#283449]">
                  {STAGE1_MODULES.map((mod) => (
                    <div key={mod.name} className="py-3 space-y-1">
                      <div className="font-mono text-sm font-medium text-[#4F8CFF]">
                        {mod.name}
                      </div>
                      <p className="text-xs text-slate-400 leading-relaxed">{mod.role}</p>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {workbenchSection === 'files' && (
              <div className="bg-[#121824] border border-[#283449] rounded-xl p-6 space-y-4">
                <div className="flex items-center justify-between gap-4">
                  <h2 className="font-display text-lg font-semibold text-slate-100 flex items-center gap-2">
                    <FolderGit2 className="w-5 h-5 text-[#4F8CFF]" />
                    <span>Stage 1 Android Project Files</span>
                  </h2>
                  <span className="text-xs font-mono text-slate-400">
                    Saved in workspace root
                  </span>
                </div>
                <div className="divide-y divide-[#283449]">
                  {STAGE1_FILES.map((file) => (
                    <div key={file.path} className="py-3 space-y-1">
                      <div className="flex items-center justify-between gap-2">
                        <code className="text-xs text-slate-100 break-all">{file.path}</code>
                        <span className="text-xs font-mono text-[#4F8CFF] shrink-0">
                          {file.module}
                        </span>
                      </div>
                      <p className="text-xs text-slate-400">{file.summary}</p>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {workbenchSection === 'limits' && (
              <div className="bg-[#121824] border border-[#283449] rounded-xl p-6 space-y-4">
                <h2 className="font-display text-lg font-semibold text-slate-100 flex items-center gap-2">
                  <AlertTriangle className="w-5 h-5 text-amber-400" />
                  <span>Manual Android Permissions &amp; Platform Boundaries</span>
                </h2>
                <div className="space-y-4 text-xs text-slate-300 leading-relaxed">
                  <div className="space-y-1">
                    <div className="font-semibold text-slate-100 flex items-center gap-1.5">
                      <CheckCircle2 className="w-4 h-4 text-emerald-400" />
                      <span>AccessibilityService Requires Explicit User Opt-In</span>
                    </div>
                    <p className="text-slate-400">
                      Android prohibits apps from programmatically enabling Accessibility services.
                      MacroFlow shows an explicit disclosure dialog and directs the user to Android
                      System Settings.
                    </p>
                  </div>
                  <div className="space-y-1">
                    <div className="font-semibold text-slate-100 flex items-center gap-1.5">
                      <CheckCircle2 className="w-4 h-4 text-emerald-400" />
                      <span>InputMethodService Requires Manual System Activation</span>
                    </div>
                    <p className="text-slate-400">
                      Users must manually enable MacroFlow Keyboard under Android Language &amp; Input
                      settings and select it as the active input method.
                    </p>
                  </div>
                  <div className="space-y-1">
                    <div className="font-semibold text-slate-100 flex items-center gap-1.5">
                      <AlertTriangle className="w-4 h-4 text-amber-400" />
                      <span>Background Timing &amp; Locked-Screen Restrictions</span>
                    </div>
                    <p className="text-slate-400">
                      Doze mode, OEM battery savers, and locked screens can delay background wakeups
                      or block cross-app Accessibility input when the screen is off. Stage 3 will use
                      a visible ForegroundService with honest timing disclaimers.
                    </p>
                  </div>
                  <div className="space-y-1">
                    <div className="font-semibold text-slate-100 flex items-center gap-1.5">
                      <AlertTriangle className="w-4 h-4 text-amber-400" />
                      <span>Target App UI Tree Dependency (ChatGPT)</span>
                    </div>
                    <p className="text-slate-400">
                      Semantic Accessibility node matching fails safely if ChatGPT updates its view
                      hierarchy or is not in the foreground—MacroFlow aborts without guessing coordinates.
                    </p>
                  </div>
                </div>
              </div>
            )}
          </section>
        </div>
      </main>

      {/* Modals for Interactive Preview */}
      {showDisclosureModal && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="bg-[#121824] border border-[#283449] rounded-2xl max-w-md w-full p-5 space-y-4">
            <h3 className="font-display text-lg font-semibold text-slate-100">
              Accessibility Service Disclosure
            </h3>
            <p className="text-xs text-slate-300 leading-relaxed">
              MacroFlow uses Android AccessibilityService strictly with your explicit permission to
              locate the message input field and submit text in the target app you select (such as
              ChatGPT). MacroFlow does not collect personal data, log passwords, or run silent
              background actions.
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowDisclosureModal(false)}
                className="px-3 py-2 text-xs text-slate-300 hover:text-white cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  setDisclosureAccepted(true);
                  setShowDisclosureModal(false);
                  if (perms.isAccessibilityServiceEnabled) {
                    setShowStartConfirmModal(true);
                  } else {
                    setBannerError(
                      'Accessibility permission is disabled. Enable MacroFlow in Android Accessibility Settings before live text dispatch (Stage 4+).'
                    );
                  }
                }}
                className="px-4 py-2 rounded-lg bg-[#4F8CFF] text-[#0B0F17] text-xs font-semibold cursor-pointer"
              >
                I Understand, Continue
              </button>
            </div>
          </div>
        </div>
      )}

      {showStartConfirmModal && selectedProfile && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="bg-[#121824] border border-[#283449] rounded-2xl max-w-md w-full p-5 space-y-4">
            <h3 className="font-display text-lg font-semibold text-slate-100">
              Confirm Automation Start
            </h3>
            <div className="space-y-2 text-xs text-slate-300">
              <p>Verify the exact target application and text before arming:</p>
              <div className="bg-[#0B0F17] border border-[#283449] rounded-lg p-3 space-y-1">
                <div>
                  <span className="text-slate-400">Target:</span>{' '}
                  <span className="font-medium text-slate-100">
                    {selectedProfile.targetApplication.displayName} (
                    {selectedProfile.targetApplication.packageName})
                  </span>
                </div>
                <div>
                  <span className="text-slate-400">Text:</span>{' '}
                  <span className="font-mono text-slate-100">
                    &quot;{selectedProfile.textToPaste}&quot;
                  </span>
                </div>
                <div>
                  <span className="text-slate-400">Initial wait:</span>{' '}
                  {selectedProfile.schedule.initialDelayAmount}{' '}
                  {unitLabel(selectedProfile.schedule.initialDelayUnit)} ·{' '}
                  {selectedProfile.autoSubmit ? 'Auto-submit enabled' : 'Paste only'}
                </div>
              </div>
            </div>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowStartConfirmModal(false)}
                className="px-3 py-2 text-xs text-slate-300 hover:text-white cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleConfirmStart}
                className="px-4 py-2 rounded-lg bg-[#4F8CFF] text-[#0B0F17] text-xs font-semibold cursor-pointer"
              >
                Arm Automation
              </button>
            </div>
          </div>
        </div>
      )}

      {showCreateProfileModal && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="bg-[#121824] border border-[#283449] rounded-2xl max-w-md w-full p-5 space-y-4">
            <h3 className="font-display text-lg font-semibold text-slate-100">
              {editingProfile ? 'Update Profile' : 'Create Profile'}
            </h3>
            <div className="space-y-3">
              <div>
                <label className="block text-xs text-slate-400 mb-1">Profile name</label>
                <input
                  type="text"
                  value={formName}
                  onChange={(e) => setFormName(e.target.value)}
                  placeholder="e.g. ChatGPT Follow-Up"
                  className="w-full px-3 py-2 rounded-lg bg-[#0B0F17] border border-[#283449] text-sm text-slate-100 focus:outline-none focus:border-[#4F8CFF]"
                />
              </div>
              <div>
                <label className="block text-xs text-slate-400 mb-1">Text to paste</label>
                <textarea
                  rows={3}
                  value={formText}
                  onChange={(e) => setFormText(e.target.value)}
                  className="w-full px-3 py-2 rounded-lg bg-[#0B0F17] border border-[#283449] text-sm font-mono text-slate-100 focus:outline-none focus:border-[#4F8CFF]"
                />
              </div>
            </div>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => {
                  setShowCreateProfileModal(false);
                  setEditingProfile(null);
                }}
                className="px-3 py-2 text-xs text-slate-300 hover:text-white cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={!formName.trim() || !formText.trim()}
                onClick={handleSaveProfile}
                className="px-4 py-2 rounded-lg bg-[#4F8CFF] text-[#0B0F17] text-xs font-semibold disabled:opacity-40 cursor-pointer"
              >
                Save
              </button>
            </div>
          </div>
        </div>
      )}

      {pendingDeleteProfile && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="bg-[#121824] border border-[#283449] rounded-2xl max-w-sm w-full p-5 space-y-4">
            <h3 className="font-display text-lg font-semibold text-slate-100">Delete Profile?</h3>
            <p className="text-xs text-slate-300">
              Delete &quot;{pendingDeleteProfile.name}&quot;? This removes the saved profile from
              local storage.
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setPendingDeleteProfile(null)}
                className="px-3 py-2 text-xs text-slate-300 hover:text-white cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleConfirmDeleteProfile}
                className="px-4 py-2 rounded-lg bg-red-500 text-white text-xs font-semibold cursor-pointer"
              >
                Delete
              </button>
            </div>
          </div>
        </div>
      )}

      {showClearHistoryModal && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="bg-[#121824] border border-[#283449] rounded-2xl max-w-sm w-full p-5 space-y-4">
            <h3 className="font-display text-lg font-semibold text-slate-100">
              Clear Execution History?
            </h3>
            <p className="text-xs text-slate-300">
              Remove all persisted execution logs from local storage?
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowClearHistoryModal(false)}
                className="px-3 py-2 text-xs text-slate-300 hover:text-white cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  setHistory([]);
                  setShowClearHistoryModal(false);
                }}
                className="px-4 py-2 rounded-lg bg-red-500 text-white text-xs font-semibold cursor-pointer"
              >
                Clear
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
