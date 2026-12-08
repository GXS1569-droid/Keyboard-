export interface Stage1SourceFile {
  path: string;
  module: string;
  summary: string;
}

export const STAGE1_MODULES = [
  {
    name: ':app',
    role: 'Jetpack Compose Material 3 UI, MainActivity, Navigation, DashboardViewModel, AppContainer',
  },
  {
    name: ':core:model',
    role: 'Kotlinx-Serializable domain models: AutomationProfile, AutomationSchedule, AutomationExecution, TargetApplication, AutomationStatus',
  },
  {
    name: ':core:datastore',
    role: 'DataStoreAutomationRepository persisting profiles (save, load, update, delete), selected profile, runtime state, and history',
  },
  {
    name: ':core:system',
    role: 'AndroidSystemInspector querying real PackageManager, AccessibilityManager, InputMethodManager, and NotificationManager state',
  },
  {
    name: ':core:automation',
    role: 'Decoupled AutomationSchedulerContract boundary prepared for Stage 3 ForegroundService & alarm coordination',
  },
  {
    name: ':core:keyboard',
    role: 'Decoupled KeyboardModuleContract boundary prepared for Stage 6 InputMethodService implementation',
  },
  {
    name: ':core:accessibility',
    role: 'Decoupled AccessibilityDispatcherContract boundary prepared for Stages 4–5 semantic node inspection',
  },
];

export const STAGE1_FILES: Stage1SourceFile[] = [
  {
    path: 'settings.gradle.kts',
    module: 'Root',
    summary: 'Declares all 7 separated Gradle modules (:app, :core:model, :core:datastore, :core:system, :core:automation, :core:keyboard, :core:accessibility)',
  },
  {
    path: 'gradle/libs.versions.toml',
    module: 'Root',
    summary: 'Pinned AGP 8.7.3, Kotlin 2.1.0, Compose BOM 2024.12.01, Navigation Compose, DataStore Preferences, Kotlinx Serialization',
  },
  {
    path: 'app/src/main/AndroidManifest.xml',
    module: ':app',
    summary: 'Declares POST_NOTIFICATIONS, FOREGROUND_SERVICE, RECEIVE_BOOT_COMPLETED, and <queries> visibility for com.openai.chatgpt',
  },
  {
    path: 'core/model/src/main/java/com/macroflow/core/model/MacroFlowModels.kt',
    module: ':core:model',
    summary: 'Defines AutomationProfile, AutomationSchedule, AutomationExecution, TargetApplication, AutomationStatus, and MacroFlowDestination',
  },
  {
    path: 'core/datastore/src/main/java/com/macroflow/core/datastore/DataStoreAutomationRepository.kt',
    module: ':core:datastore',
    summary: 'Implements DataStore persistence for multi-profile CRUD, selected profile, runtime countdown state, and execution history',
  },
  {
    path: 'core/system/src/main/java/com/macroflow/core/system/AndroidSystemInspector.kt',
    module: ':core:system',
    summary: 'Reads live Android Accessibility, IME keyboard, notification, and ChatGPT package installation status + Settings intents',
  },
  {
    path: 'core/automation/src/main/java/com/macroflow/core/automation/AutomationSchedulerContract.kt',
    module: ':core:automation',
    summary: 'Stage 3 scheduler module boundary cleanly separated from keyboard and UI layers',
  },
  {
    path: 'core/keyboard/src/main/java/com/macroflow/core/keyboard/KeyboardModuleContract.kt',
    module: ':core:keyboard',
    summary: 'Stage 6 InputMethodService module boundary decoupled from automation scheduling',
  },
  {
    path: 'core/accessibility/src/main/java/com/macroflow/core/accessibility/AccessibilityDispatcherContract.kt',
    module: ':core:accessibility',
    summary: 'Stages 4–5 AccessibilityNodeInfo semantic field lookup and dispatch contract',
  },
  {
    path: 'app/src/main/java/com/macroflow/app/MainActivity.kt',
    module: ':app',
    summary: 'Edge-to-edge ComponentActivity hosting MacroFlowTheme and runtime POST_NOTIFICATIONS permission launcher',
  },
  {
    path: 'app/src/main/java/com/macroflow/app/ui/theme/Theme.kt',
    module: ':app',
    summary: 'Dark-first Material 3 color scheme (Obsidian #0B0F17, Slate #121824, Cobalt #4F8CFF, Crimson #EF4444)',
  },
  {
    path: 'app/src/main/java/com/macroflow/app/ui/dashboard/DashboardViewModel.kt',
    module: ':app',
    summary: 'MVVM state holder combining DataStore flows, 1-second ticker countdown, permission checks, and safety confirmation gates',
  },
  {
    path: 'app/src/main/java/com/macroflow/app/ui/dashboard/DashboardScreen.kt',
    module: ':app',
    summary: 'Stage 1 Compose Dashboard with Emergency Stop, Automation Status Card, Start/Pause/Resume/Stop controls, Readiness, and History',
  },
  {
    path: 'app/src/main/java/com/macroflow/app/ui/navigation/MacroFlowNavHost.kt',
    module: ':app',
    summary: 'TopAppBar (logo, status, Settings shortcut), 5-destination NavigationBar, Saved Profiles CRUD, and System Settings routes',
  },
];

export const STAGE_ROADMAP = [
  { stage: 'Stage 1', title: 'Project Foundation & Dashboard', status: 'Implemented' },
  { stage: 'Stage 2', title: 'Full Automation Profile Editor & App Picker', status: 'Next' },
  { stage: 'Stage 3', title: 'Timer, ForegroundService & Repeat Scheduler', status: 'Planned' },
  { stage: 'Stage 4', title: 'Accessibility Integration & Field Detection', status: 'Planned' },
  { stage: 'Stage 5', title: 'ChatGPT Auto-Paste & Semantic Submit', status: 'Planned' },
  { stage: 'Stage 6', title: 'Custom Android InputMethodService Keyboard', status: 'Planned' },
  { stage: 'Stage 7', title: 'Full History, Error Diagnostics & Polish', status: 'Planned' },
  { stage: 'Stage 8', title: 'Unit Tests, Compatibility & Release Prep', status: 'Planned' },
];
