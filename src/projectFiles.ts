import JSZip from 'jszip';

export interface ProjectFile {
  path: string;
  name: string;
  group: string;
  language: string;
  content: string;
  lines: number;
  bytes: number;
}

const rawModules = import.meta.glob<string>(
  [
    '/android-project/**/*',
    '/android-project/.github/**/*',
  ],
  {
    query: '?raw',
    import: 'default',
    eager: true,
  }
);

function detectLanguage(path: string): string {
  if (path.endsWith('.kt')) return 'Kotlin';
  if (path.endsWith('.kts')) return 'Gradle Kotlin DSL';
  if (path.endsWith('.xml')) return 'XML';
  if (path.endsWith('.toml')) return 'TOML';
  if (path.endsWith('.properties')) return 'Properties';
  if (path.endsWith('.pro')) return 'ProGuard';
  if (path.endsWith('.yml') || path.endsWith('.yaml')) return 'YAML';
  if (path.endsWith('.md')) return 'Markdown';
  return 'Text';
}

function detectGroup(relativePath: string): string {
  if (relativePath.startsWith('app/src/main/java/com/mobilesync/app/core/')) {
    return 'Core Sync Engine';
  }
  if (relativePath.startsWith('app/src/main/java/com/mobilesync/app/data/')) {
    return 'Local Room Database';
  }
  if (relativePath.startsWith('app/src/main/java/com/mobilesync/app/receivers/')) {
    return 'Broadcast Receivers';
  }
  if (relativePath.startsWith('app/src/main/java/com/mobilesync/app/services/')) {
    return 'Background Services';
  }
  if (relativePath.startsWith('app/src/main/java/com/mobilesync/app/ui/')) {
    return 'Compose UI';
  }
  if (relativePath.startsWith('app/src/main/java/')) {
    return 'Application Entry';
  }
  if (relativePath.startsWith('app/src/main/res/')) {
    return 'Android Resources';
  }
  if (relativePath.endsWith('AndroidManifest.xml')) {
    return 'Manifest';
  }
  if (relativePath.startsWith('.github/')) {
    return 'CI APK Build';
  }
  return 'Gradle & Config';
}

const GROUP_ORDER = [
  'Manifest',
  'Application Entry',
  'Core Sync Engine',
  'Local Room Database',
  'Broadcast Receivers',
  'Background Services',
  'Compose UI',
  'Android Resources',
  'Gradle & Config',
  'CI APK Build',
];

export const ANDROID_PROJECT_FILES: ProjectFile[] = Object.entries(rawModules)
  .map(([fullPath, content]) => {
    const relativePath = fullPath.replace(/^\/android-project\//, '');
    const parts = relativePath.split('/');
    const name = parts[parts.length - 1] ?? relativePath;
    const text = typeof content === 'string' ? content : '';
    return {
      path: relativePath,
      name,
      group: detectGroup(relativePath),
      language: detectLanguage(relativePath),
      content: text,
      lines: text.split('\n').length,
      bytes: new TextEncoder().encode(text).length,
    };
  })
  .sort((a, b) => {
    const gDiff = GROUP_ORDER.indexOf(a.group) - GROUP_ORDER.indexOf(b.group);
    if (gDiff !== 0) return gDiff;
    return a.path.localeCompare(b.path);
  });

export const PROJECT_STATS = {
  fileCount: ANDROID_PROJECT_FILES.length,
  kotlinFiles: ANDROID_PROJECT_FILES.filter((f) => f.path.endsWith('.kt')).length,
  totalLines: ANDROID_PROJECT_FILES.reduce((sum, f) => sum + f.lines, 0),
  totalBytes: ANDROID_PROJECT_FILES.reduce((sum, f) => sum + f.bytes, 0),
};

export async function downloadAndroidProjectZip(): Promise<void> {
  const zip = new JSZip();
  const root = zip.folder('MobileSync');
  if (!root) return;

  for (const file of ANDROID_PROJECT_FILES) {
    root.file(file.path, file.content);
  }

  const blob = await zip.generateAsync({ type: 'blob' });
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = 'MobileSync-AndroidStudio.zip';
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  URL.revokeObjectURL(url);
}

export function downloadSingleFile(file: ProjectFile): void {
  const blob = new Blob([file.content], { type: 'text/plain;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = file.name;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  URL.revokeObjectURL(url);
}

export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  return `${(bytes / 1024).toFixed(1)} KB`;
}
