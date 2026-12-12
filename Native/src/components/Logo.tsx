import { memo } from 'react';
import Svg, { ClipPath, Defs, G, LinearGradient, Path, Stop } from 'react-native-svg';

/** The rounded tile, also the clip for the two soft shapes on it. */
const TILE = 'M840 0H300C134.3 0 0 134.3 0 300V838C0 1003.7 134.3 1138 300 1138H840C1005.7 1138 1140 1003.7 1140 838V300C1140 134.3 1005.7 0 840 0Z';
const GLOW_TOP = 'M0 0H822C742 98 562 158 382 208C202 258 82 368 0 588V0Z';
const GLOW_BOTTOM = 'M1140 688C1022 768 942 908 802 978C642 1058 422 1068 242 1138H1140V688Z';
const MARK_SPINE =
  'M370 261.4H560.9C670 261.4 751.8 302.2 806.4 373L615.5 445.6C551.8 470.1 512.7 506.4 512.7 560.8V822.2C512.7 844.6 501.5 855.8 479.1 855.8H367.3C344.8 855.8 333.6 844.6 333.6 822.2V294.9C333.6 272.6 345.8 261.4 370 261.4Z';
const MARK_FLAP = 'M552.7 567.2V545.4C552.7 507.3 570.9 485.5 606.4 471.9L809.1 407.5C831.5 401.4 842.7 409.9 842.7 432.9V456.5L552.7 567.2Z';
/** The wallet body with its round clasp cut out (even-odd fill). */
const MARK_BODY =
  'M552.7 633.4C552.7 610.3 562.4 594.6 581.9 586.1L818.3 497C842.5 487.9 854.5 497.6 854.5 526.1V677C854.5 700.1 845.9 716.4 828.5 726.1L581.9 851.6C562.4 861.3 552.7 854 552.7 829.8V633.4Z' +
  'M775.5 624.4a30.9 30.9 0 1 0 61.8 0a30.9 30.9 0 1 0 -61.8 0Z';

/** The DayBook logo (assets/brand/daybook-logo-rounded.svg), drawn natively so it stays sharp at any size. */
export const Logo = memo(function Logo({ size = 72 }: { size?: number }) {
  return (
    <Svg width={size} height={(size * 1138) / 1140} viewBox="0 0 1140 1138">
      <Defs>
        <LinearGradient id="bg" x1="0" y1="0" x2="1138" y2="1140" gradientUnits="userSpaceOnUse">
          <Stop offset="0" stopColor="#FFB833" />
          <Stop offset="0.28" stopColor="#FF7A14" />
          <Stop offset="0.65" stopColor="#FF5A0A" />
          <Stop offset="1" stopColor="#F5300A" />
        </LinearGradient>
        <LinearGradient id="mark" x1="333.6" y1="261.4" x2="610.4" y2="811.7" gradientUnits="userSpaceOnUse">
          <Stop offset="0" stopColor="#FFFFFF" />
          <Stop offset="1" stopColor="#FCEDEA" />
        </LinearGradient>
        <ClipPath id="tile">
          <Path d={TILE} />
        </ClipPath>
      </Defs>
      <Path d={TILE} fill="url(#bg)" />
      <G clipPath="url(#tile)">
        <Path d={GLOW_TOP} fill="#FFC24A" opacity={0.18} />
        <Path d={GLOW_BOTTOM} fill="#E82A05" opacity={0.18} />
      </G>
      <Path d={MARK_SPINE} fill="url(#mark)" />
      <Path d={MARK_FLAP} fill="url(#mark)" />
      <Path d={MARK_BODY} fill="url(#mark)" fillRule="evenodd" />
    </Svg>
  );
});
