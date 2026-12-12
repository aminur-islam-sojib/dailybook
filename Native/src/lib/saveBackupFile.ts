import { Directory } from 'expo-file-system';

import { folderLabel } from './backup';

export type SaveResult =
  | { ok: true; fileName: string; folder: string; folderUri: string }
  | { ok: false; cancelled: true }
  | { ok: false; cancelled?: false; error: string };

async function writeTo(dir: Directory, fileName: string, text: string) {
  const file = dir.createFile(fileName, 'application/json');
  await file.write(text);
  // Android may rename the file if one with that name exists ("x (1).json").
  return file.name || fileName;
}

/**
 * Saves the backup with Android's folder picker. The picked folder is kept
 * (Android remembers the permission), so the next backup needs no picking:
 * pass its uri back as folderUri. pick: true always asks for a folder.
 */
export async function saveBackupFile(text: string, fileName: string, folderUri: string | null, pick: boolean): Promise<SaveResult> {
  if (folderUri && !pick) {
    try {
      const saved = await writeTo(new Directory(folderUri), fileName, text);
      return { ok: true, fileName: saved, folder: folderLabel(folderUri), folderUri };
    } catch {
      // Folder deleted or permission gone: ask for a folder below.
    }
  }
  let dir: Directory;
  try {
    dir = await Directory.pickDirectoryAsync(folderUri ?? undefined);
  } catch {
    return { ok: false, cancelled: true };
  }
  if (!dir) return { ok: false, cancelled: true };
  try {
    const saved = await writeTo(dir, fileName, text);
    return { ok: true, fileName: saved, folder: folderLabel(dir.uri), folderUri: dir.uri };
  } catch (e) {
    return { ok: false, error: `Couldn't save in that folder. Try another one, like Download. ${e instanceof Error ? e.message : ''}`.trim() };
  }
}
