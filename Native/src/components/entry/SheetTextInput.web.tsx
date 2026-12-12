// Web preview: gorhom's BottomSheetTextInput crashes on blur in the browser
// (it calls TextInput.State.currentlyFocusedInput, which react-native-web
// doesn't have). There's no on-screen keyboard to dodge, so a plain input is
// fine. The browser's focus outline is hidden to match the phone.
import type { ComponentProps } from 'react';
import { TextInput } from 'react-native';

// React 19: `ref` arrives as a normal prop and is passed straight through.
export function SheetTextInput({ style, ...rest }: ComponentProps<typeof TextInput>) {
  return <TextInput {...rest} style={[style, { outlineStyle: 'none' } as object]} />;
}
