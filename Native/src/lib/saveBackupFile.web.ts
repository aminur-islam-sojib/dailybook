export type SaveResult =
  | { ok: true; fileName: string; folder: string; folderUri: string }
  | { ok: false; cancelled: true }
  | { ok: false; cancelled?: false; error: string };

/** Web preview: the browser downloads the file. */
export async function saveBackupFile(text: string, fileName: string, _folderUri: string | null, _pick: boolean): Promise<SaveResult> {
  const url = URL.createObjectURL(new Blob([text], { type: 'application/json' }));
  const a = document.createElement('a');
  a.href = url;
  a.download = fileName;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  return { ok: true, fileName, folder: 'Downloads', folderUri: 'web' };
}
