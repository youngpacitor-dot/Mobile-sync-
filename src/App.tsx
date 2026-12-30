import { useEffect, useMemo, useState } from 'react';
import {
  Check,
  Copy,
  Download,
  FileCode2,
  FolderOpen,
  Moon,
  Search,
  Sun,
} from 'lucide-react';
import {
  ANDROID_PROJECT_FILES,
  PROJECT_STATS,
  downloadAndroidProjectZip,
  downloadSingleFile,
  formatBytes,
  type ProjectFile,
} from './projectFiles';

type ViewMode = 'source' | 'overview' | 'build';

export default function App() {
  const [dark, setDark] = useState(false);
  const [view, setView] = useState<ViewMode>('source');
  const [search, setSearch] = useState('');
  const [selectedPath, setSelectedPath] = useState<string>(
    () =>
      ANDROID_PROJECT_FILES.find((f) => f.name === 'AndroidManifest.xml')?.path ??
      ANDROID_PROJECT_FILES[0]?.path ??
      ''
  );
  const [copied, setCopied] = useState(false);
  const [zipping, setZipping] = useState(false);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', dark);
  }, [dark]);

  const filteredFiles = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return ANDROID_PROJECT_FILES;
    return ANDROID_PROJECT_FILES.filter(
      (f) =>
        f.path.toLowerCase().includes(q) ||
        f.group.toLowerCase().includes(q) ||
        f.content.toLowerCase().includes(q)
    );
  }, [search]);

  const groupedFiles = useMemo(() => {
    const map = new Map<string, ProjectFile[]>();
    for (const file of filteredFiles) {
      const list = map.get(file.group) ?? [];
      list.push(file);
      map.set(file.group, list);
    }
    return Array.from(map.entries());
  }, [filteredFiles]);

  const selectedFile = useMemo(
    () =>
      ANDROID_PROJECT_FILES.find((f) => f.path === selectedPath) ??
      ANDROID_PROJECT_FILES[0] ??
      null,
    [selectedPath]
  );

  const handleCopy = async () => {
    if (!selectedFile) return;
    await navigator.clipboard.writeText(selectedFile.content);
    setCopied(true);
    window.setTimeout(() => setCopied(false), 1800);
  };

  const handleDownloadZip = async () => {
    setZipping(true);
    try {
      await downloadAndroidProjectZip();
    } finally {
      setZipping(false);
    }
  };

  const lines = useMemo(() => selectedFile?.content.split('\n') ?? [], [selectedFile]);

  return (
    <div className="min-h-screen flex flex-col bg-slate-50 text-slate-900 dark:bg-slate-950 dark:text-slate-100">
      {/* Top Bar: 3-zone contract */}
      <header className="sticky top-0 z-20 flex items-center justify-between gap-8 px-6 h-16 bg-white dark:bg-slate-900 border-b border-slate-200 dark:border-slate-800">
        <button
          type="button"
          onClick={() => setView('source')}
          className="text-lg font-bold tracking-tight text-slate-900 dark:text-slate-50 whitespace-nowrap shrink-0 cursor-pointer"
        >
          Mobile Sync
        </button>

        <nav className="hidden md:flex items-center gap-6 text-sm font-medium">
          <button
            type="button"
            onClick={() => setView('source')}
            className={`py-1 border-b-2 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
              view === 'source'
                ? 'border-sky-600 text-slate-900 dark:border-sky-400 dark:text-slate-50'
                : 'border-transparent text-slate-600 hover:text-slate-900 dark:text-slate-400 dark:hover:text-slate-100'
            }`}
          >
            Source Files
          </button>
          <button
            type="button"
            onClick={() => setView('overview')}
            className={`py-1 border-b-2 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
              view === 'overview'
                ? 'border-sky-600 text-slate-900 dark:border-sky-400 dark:text-slate-50'
                : 'border-transparent text-slate-600 hover:text-slate-900 dark:text-slate-400 dark:hover:text-slate-100'
            }`}
          >
            Architecture
          </button>
          <button
            type="button"
            onClick={() => setView('build')}
            className={`py-1 border-b-2 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
              view === 'build'
                ? 'border-sky-600 text-slate-900 dark:border-sky-400 dark:text-slate-50'
                : 'border-transparent text-slate-600 hover:text-slate-900 dark:text-slate-400 dark:hover:text-slate-100'
            }`}
          >
            Build APK
          </button>
        </nav>

        <button
          type="button"
          onClick={handleDownloadZip}
          disabled={zipping}
          className="inline-flex items-center gap-2 px-4 py-2 text-sm font-medium rounded-lg bg-sky-600 text-white hover:bg-sky-700 disabled:opacity-60 transition-colors whitespace-nowrap shrink-0 cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-600"
        >
          <Download className="w-4 h-4" />
          {zipping ? 'Packaging...' : 'Download ZIP'}
        </button>
      </header>

      {/* Secondary mobile view switcher & theme toggle bar */}
      <div className="flex items-center justify-between gap-4 px-6 py-3 border-b border-slate-200 dark:border-slate-800 bg-slate-100/70 dark:bg-slate-900/50">
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-slate-600 dark:text-slate-400 tabular-nums">
          <span>Native Android Kotlin project</span>
          <span aria-hidden="true">·</span>
          <span>Package com.mobilesync.app</span>
          <span aria-hidden="true">·</span>
          <span>{PROJECT_STATS.fileCount} files</span>
          <span aria-hidden="true">·</span>
          <span>{PROJECT_STATS.kotlinFiles} Kotlin sources</span>
          <span aria-hidden="true">·</span>
          <span>{PROJECT_STATS.totalLines.toLocaleString()} lines</span>
          <span aria-hidden="true">·</span>
          <span>{formatBytes(PROJECT_STATS.totalBytes)}</span>
        </div>

        <div className="flex items-center gap-3 shrink-0">
          <div className="flex md:hidden items-center gap-1 p-0.5 bg-slate-200 dark:bg-slate-800 rounded-md text-xs">
            {(['source', 'overview', 'build'] as ViewMode[]).map((mode) => (
              <button
                key={mode}
                type="button"
                onClick={() => setView(mode)}
                className={`px-2.5 py-1 rounded font-medium capitalize whitespace-nowrap shrink-0 ${
                  view === mode
                    ? 'bg-white text-slate-900 dark:bg-slate-950 dark:text-slate-100'
                    : 'text-slate-600 dark:text-slate-400'
                }`}
              >
                {mode}
              </button>
            ))}
          </div>

          <button
            type="button"
            onClick={() => setDark((prev) => !prev)}
            aria-label={dark ? 'Switch to light theme' : 'Switch to dark theme'}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          >
            {dark ? <Sun className="w-3.5 h-3.5" /> : <Moon className="w-3.5 h-3.5" />}
            {dark ? 'Light' : 'Dark'}
          </button>
        </div>
      </div>

      {/* Main Content */}
      {view === 'source' && (
        <div className="flex-1 flex flex-col lg:flex-row min-h-0">
          {/* File Explorer Sidebar */}
          <aside className="w-full lg:w-72 shrink-0 border-b lg:border-b-0 lg:border-r border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 flex flex-col">
            <div className="p-3 border-b border-slate-200 dark:border-slate-800">
              <label className="relative block">
                <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
                <input
                  type="text"
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder="Filter files or code..."
                  className="w-full pl-9 pr-3 py-2 text-sm rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-950 text-slate-900 dark:text-slate-100 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-sky-500"
                />
              </label>
            </div>

            <div className="overflow-y-auto max-h-72 lg:max-h-[calc(100vh-12rem)] p-2 space-y-4">
              {groupedFiles.length === 0 ? (
                <div className="p-4 text-sm text-slate-500 dark:text-slate-400">
                  No project files match "{search}".
                </div>
              ) : (
                groupedFiles.map(([group, files]) => (
                  <div key={group}>
                    <div className="flex items-center gap-1.5 px-2 pb-1 text-xs font-semibold text-slate-500 dark:text-slate-400">
                      <FolderOpen className="w-3.5 h-3.5" />
                      <span>{group}</span>
                    </div>
                    <ul className="space-y-0.5">
                      {files.map((file) => {
                        const active = selectedFile?.path === file.path;
                        return (
                          <li key={file.path}>
                            <button
                              type="button"
                              onClick={() => setSelectedPath(file.path)}
                              className={`w-full flex items-center justify-between gap-2 px-2.5 py-1.5 rounded-md text-left text-xs transition-colors cursor-pointer ${
                                active
                                  ? 'bg-sky-50 text-sky-900 dark:bg-sky-950/60 dark:text-sky-200 font-medium'
                                  : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                              }`}
                            >
                              <span className="flex items-center gap-2 min-w-0">
                                <FileCode2 className="w-3.5 h-3.5 shrink-0 opacity-70" />
                                <span className="truncate">{file.name}</span>
                              </span>
                              <span className="text-[11px] text-slate-400 tabular-nums shrink-0">
                                {file.lines}
                              </span>
                            </button>
                          </li>
                        );
                      })}
                    </ul>
                  </div>
                ))
              )}
            </div>
          </aside>

          {/* Code Viewer Pane */}
          <main className="flex-1 min-w-0 flex flex-col bg-slate-50 dark:bg-slate-950">
            {selectedFile ? (
              <>
                <div className="flex flex-wrap items-center justify-between gap-3 px-5 py-3 border-b border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900">
                  <div className="min-w-0">
                    <div className="text-sm font-mono font-medium text-slate-900 dark:text-slate-100 truncate">
                      {selectedFile.path}
                    </div>
                    <div className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                      {selectedFile.language} · {selectedFile.lines} lines ·{' '}
                      {formatBytes(selectedFile.bytes)}
                    </div>
                  </div>
                  <div className="flex items-center gap-2 shrink-0">
                    <button
                      type="button"
                      onClick={handleCopy}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors cursor-pointer"
                    >
                      {copied ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                      {copied ? 'Copied' : 'Copy'}
                    </button>
                    <button
                      type="button"
                      onClick={() => downloadSingleFile(selectedFile)}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors cursor-pointer"
                    >
                      <Download className="w-3.5 h-3.5" />
                      Save File
                    </button>
                  </div>
                </div>

                <div className="flex-1 overflow-auto p-4 lg:p-6">
                  <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 overflow-x-auto">
                    <table className="w-full border-collapse text-xs font-mono leading-6">
                      <tbody>
                        {lines.map((line, index) => (
                          <tr
                            key={index}
                            className="hover:bg-slate-50 dark:hover:bg-slate-800/50"
                          >
                            <td className="select-none text-right pr-4 pl-3 py-0 text-slate-400 dark:text-slate-600 tabular-nums align-top w-12">
                              {index + 1}
                            </td>
                            <td className="pr-4 py-0 whitespace-pre text-slate-800 dark:text-slate-200">
                              {line || ' '}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
              </>
            ) : (
              <div className="p-8 text-sm text-slate-500">Select a file to inspect.</div>
            )}
          </main>
        </div>
      )}

      {view === 'overview' && (
        <main className="max-w-5xl w-full mx-auto px-6 py-10 space-y-10">
          <section className="space-y-3">
            <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50 text-balance">
              Offline GSM SMS synchronization project for Android Studio
            </h1>
            <p className="text-base text-slate-600 dark:text-slate-300 max-w-3xl leading-relaxed">
              This repository packages the complete native Kotlin Android project under{' '}
              <code className="font-mono text-sm">android-project/</code>. It is not a web
              simulation: Android APKs cannot be compiled or installed inside this browser
              environment, so every real Kotlin source, Gradle file, Room schema, BroadcastReceiver,
              and Jetpack Compose screen is ready to download and open directly in Android Studio.
            </p>
          </section>

          <section className="grid grid-cols-1 md:grid-cols-2 gap-6">
            <div className="p-6 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 space-y-3">
              <h2 className="text-base font-semibold">Incoming SMS Format</h2>
              <pre className="p-4 rounded-lg bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 text-xs font-mono text-slate-800 dark:text-slate-200 overflow-x-auto leading-relaxed">{`MOBILE SYNC

From: [Sender phone number]
Name: [Saved contact name or phone number]
To: [Receiving SIM name or SIM 1/SIM 2]

Message:
[Original received message]`}</pre>
            </div>

            <div className="p-6 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 space-y-3">
              <h2 className="text-base font-semibold">Outgoing SMS Format</h2>
              <pre className="p-4 rounded-lg bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 text-xs font-mono text-slate-800 dark:text-slate-200 overflow-x-auto leading-relaxed">{`MOBILE SYNC

From: [Sending SIM name or SIM 1/SIM 2]
To: [Destination phone number]
Name: [Saved contact name or phone number]

Message:
[Original sent message]`}</pre>
            </div>
          </section>

          <section className="border border-slate-200 dark:border-slate-800 rounded-xl bg-white dark:bg-slate-900 overflow-hidden">
            <div className="px-6 py-4 border-b border-slate-200 dark:border-slate-800">
              <h2 className="text-base font-semibold">Included Native Components</h2>
            </div>
            <div className="divide-y divide-slate-200 dark:divide-slate-800 text-sm">
              {[
                {
                  name: 'Strict Offline Manifest',
                  detail:
                    'No INTERNET or ACCESS_NETWORK_STATE permissions. Cloud backup and device transfer excluded in XML rules.',
                },
                {
                  name: 'SmsSyncEngine & SmsStatusReceiver',
                  detail:
                    'SHA-256 deduplication, loop protection, multipart divideMessage splitting, per-part sent & delivery callbacks, and retry queue.',
                },
                {
                  name: 'SimManager & ContactLookup',
                  detail:
                    'Single-SIM and dual-SIM subscription selection, cellular ServiceState check, Unknown SIM fallback, and exact contact name lookup.',
                },
                {
                  name: 'Default SMS App Role Components',
                  detail:
                    'SmsDeliverReceiver, MmsDeliverReceiver, HeadlessSmsSendService, and ComposeSmsActivity for reliable Android-supported outgoing sync.',
                },
                {
                  name: 'SyncForegroundService & BootCompletedReceiver',
                  detail:
                    'Transparent low-priority notification with Turn Off action, TelephonyCallback signal recovery retries, and optional OutgoingSmsObserver.',
                },
                {
                  name: 'Room Database & Material 3 Compose UI',
                  detail:
                    'Local SQLite persistence via Room + SharedPreferences, Dark/Light themes, Dashboard, Messages composer, History search/filters, and Settings.',
                },
              ].map((item) => (
                <div key={item.name} className="px-6 py-4 grid grid-cols-1 md:grid-cols-3 gap-2">
                  <div className="font-medium text-slate-900 dark:text-slate-100">{item.name}</div>
                  <div className="md:col-span-2 text-slate-600 dark:text-slate-400">
                    {item.detail}
                  </div>
                </div>
              ))}
            </div>
          </section>

          <section className="p-6 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 space-y-2">
            <h2 className="text-base font-semibold">Important Android Platform Limitations</h2>
            <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
              Ordinary third-party Android apps cannot universally intercept outgoing SMS sent from
              every OEM messaging app or RCS client. Outgoing synchronization is guaranteed when the
              device owner grants Mobile Sync the Default SMS App role ({' '}
              <code className="font-mono text-xs">RoleManager.ROLE_SMS</code>). An optional{' '}
              <code className="font-mono text-xs">ContentObserver</code> watches classic SMS rows as
              a transparent best-effort fallback while the visible foreground service is running.
            </p>
          </section>
        </main>
      )}

      {view === 'build' && (
        <main className="max-w-4xl w-full mx-auto px-6 py-10 space-y-8">
          <div className="space-y-2">
            <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
              Generate an installable APK
            </h1>
            <p className="text-sm text-slate-600 dark:text-slate-400">
              Download the archive using the button in the top bar, then build locally in Android
              Studio or automatically via the included GitHub Actions workflow.
            </p>
          </div>

          <section className="p-6 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 space-y-4">
            <h2 className="text-base font-semibold">01. Build with Android Studio</h2>
            <ol className="list-decimal list-inside space-y-2 text-sm text-slate-700 dark:text-slate-300">
              <li>Extract <code className="font-mono text-xs">MobileSync-AndroidStudio.zip</code>.</li>
              <li>Open the <code className="font-mono text-xs">MobileSync</code> folder in Android Studio (Ladybug or newer).</li>
              <li>Wait for Gradle sync to finish (AGP 8.7.3, Kotlin 2.0.21, JDK 17, compileSdk 35).</li>
              <li>Select <strong>Build → Build Bundle(s) / APK(s) → Build APK(s)</strong>.</li>
              <li>Install <code className="font-mono text-xs">app/build/outputs/apk/debug/app-debug.apk</code> on Phone A.</li>
            </ol>
          </section>

          <section className="p-6 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 space-y-4">
            <h2 className="text-base font-semibold">02. Build from Command Line</h2>
            <pre className="p-4 rounded-lg bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 text-xs font-mono text-slate-800 dark:text-slate-200 overflow-x-auto">
              gradle assembleDebug
            </pre>
            <p className="text-sm text-slate-600 dark:text-slate-400">
              You can also push the extracted folder to a GitHub repository and run the included{' '}
              <code className="font-mono text-xs">.github/workflows/build-apk.yml</code> workflow to
              download the compiled APK artifact without installing Android Studio.
            </p>
          </section>

          <section className="p-6 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 space-y-3">
            <h2 className="text-base font-semibold">03. First-Time Setup on Phone A</h2>
            <ol className="list-decimal list-inside space-y-2 text-sm text-slate-700 dark:text-slate-300">
              <li>Grant SMS, Contacts, Phone State, and Notifications permissions.</li>
              <li>Enter Phone B&apos;s cellular number and tap Save.</li>
              <li>Select your preferred sending SIM (or leave as System Default).</li>
              <li>Grant the Default SMS App role if you want guaranteed outgoing SMS forwarding.</li>
              <li>Exempt Mobile Sync from battery optimization and turn Synchronization ON.</li>
            </ol>
          </section>
        </main>
      )}
    </div>
  );
}
