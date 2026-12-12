import type { DocumentPickerAsset } from 'expo-document-picker';
import { File } from 'expo-file-system';

/** Reads a file chosen with expo-document-picker as text (Android). */
export function readPickedFile(asset: DocumentPickerAsset): Promise<string> {
  return new File(asset.uri).text();
}
