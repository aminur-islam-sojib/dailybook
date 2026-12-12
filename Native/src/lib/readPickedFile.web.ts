import type { DocumentPickerAsset } from 'expo-document-picker';

/** Reads a file chosen with expo-document-picker as text (web preview). */
export function readPickedFile(asset: DocumentPickerAsset): Promise<string> {
  if (asset.file) return asset.file.text();
  return fetch(asset.uri).then((r) => r.text());
}
