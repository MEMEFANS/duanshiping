import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from 'playwright-core';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(__dirname, '..');
const svgDir = path.join(root, 'artwork', 'posters', 'svg');
const drawableDir = path.join(root, 'app', 'src', 'main', 'res', 'drawable-nodpi');
fs.mkdirSync(svgDir, { recursive: true });
fs.mkdirSync(drawableDir, { recursive: true });

const stars = (list) =>
  list
    .map(
      ([x, y, r, o = 0.8]) =>
        `<circle cx="${x}" cy="${y}" r="${r}" fill="#FFF4D9" opacity="${o}"/>`,
    )
    .join('');

function wrap(key, defs, body) {
  return `<svg xmlns="http://www.w3.org/2000/svg" width="720" height="960" viewBox="0 0 720 960">
  <defs>
    ${defs}
    <filter id="${key}-glow" x="-120%" y="-120%" width="340%" height="340%">
      <feGaussianBlur stdDeviation="22"/>
    </filter>
    <filter id="${key}-blur" x="-50%" y="-50%" width="200%" height="200%">
      <feGaussianBlur stdDeviation="10"/>
    </filter>
    <filter id="${key}-grain" x="0" y="0" width="100%" height="100%">
      <feTurbulence type="fractalNoise" baseFrequency="0.82" numOctaves="2" seed="11" stitchTiles="stitch"/>
      <feColorMatrix type="saturate" values="0"/>
    </filter>
  </defs>
  ${body}
  <rect width="720" height="960" filter="url(#${key}-grain)" opacity="0.13" style="mix-blend-mode:overlay"/>
</svg>`;
}

const posters = {};

/* ------------------------------------------------------------------ */
/* 01 · 午夜窗影                                                       */
/* ------------------------------------------------------------------ */
posters['midnight-letter'] = wrap(
  'midnight',
  `
  <linearGradient id="ml-bg" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#081125"/><stop offset="0.55" stop-color="#172340"/><stop offset="1" stop-color="#090E1B"/>
  </linearGradient>
  <linearGradient id="ml-sky" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#101C48"/><stop offset="0.55" stop-color="#683B63"/><stop offset="1" stop-color="#F29B5C"/>
  </linearGradient>
  <radialGradient id="ml-warm" cx="0.5" cy="0.5" r="0.5">
    <stop offset="0" stop-color="#FFDDA1" stop-opacity="0.9"/><stop offset="1" stop-color="#FF9B55" stop-opacity="0"/>
  </radialGradient>
  <linearGradient id="ml-desk" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#3B2B3B"/><stop offset="1" stop-color="#1C1525"/>
  </linearGradient>
  <linearGradient id="ml-paper" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#FFF8E9"/><stop offset="1" stop-color="#F0D7B2"/>
  </linearGradient>
  `,
  `
  <rect width="720" height="960" fill="url(#ml-bg)"/>
  ${stars([[70, 120, 1.8], [180, 80, 1.3, 0.5], [255, 205, 1.6, 0.7], [95, 330, 1.2, 0.5], [650, 70, 1.9], [690, 360, 1.4, 0.6], [35, 480, 1.5, 0.5], [645, 585, 1.2, 0.5]])}
  <circle cx="516" cy="330" r="340" fill="url(#ml-warm)" opacity="0.5"/>

  <!-- 拱窗 -->
  <path d="M386 555 V262 A134 134 0 0 1 654 262 V555 Z" fill="url(#ml-sky)" stroke="#39374A" stroke-width="12"/>
  <path d="M386 555 V262 A134 134 0 0 1 654 262 V555" fill="none" stroke="#756557" stroke-width="2" opacity="0.65"/>
  <path d="M520 128 V555 M386 360 H654 M386 462 H654" stroke="#262A41" stroke-width="7"/>
  <path d="M386 556 H654" stroke="#433A48" stroke-width="16"/>
  <!-- 城市与钟面 -->
  <g opacity="0.85">
    <rect x="397" y="470" width="32" height="84" fill="#1A2448"/>
    <rect x="432" y="442" width="48" height="112" fill="#141F40"/>
    <rect x="484" y="482" width="36" height="72" fill="#1C2648"/>
    <rect x="526" y="426" width="46" height="128" fill="#151F40"/>
    <rect x="576" y="465" width="30" height="89" fill="#1B2548"/>
    <rect x="610" y="448" width="40" height="106" fill="#131D3C"/>
    ${[
      [406, 490], [442, 465], [454, 490], [494, 505], [537, 450], [548, 480], [583, 490], [620, 470], [630, 502],
    ].map(([x, y]) => `<rect x="${x}" y="${y}" width="5" height="8" fill="#FFD38B" opacity="0.8"/>`).join('')}
  </g>
  <circle cx="558" cy="234" r="52" fill="#FFE2B0" opacity="0.13" stroke="#FFDBA6" stroke-width="2"/>
  <circle cx="558" cy="234" r="42" fill="none" stroke="#FFDBA6" stroke-width="1" opacity="0.6"/>
  ${Array.from({ length: 12 }, (_, i) => {
    const a = (i / 12) * Math.PI * 2;
    const x1 = 558 + Math.cos(a) * 35;
    const y1 = 234 + Math.sin(a) * 35;
    const x2 = 558 + Math.cos(a) * 40;
    const y2 = 234 + Math.sin(a) * 40;
    return `<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="#FFDBA6" stroke-width="2" opacity="0.8"/>`;
  }).join('')}
  <path d="M558 234 V202 M558 234 V224" stroke="#FFDBA6" stroke-width="4" stroke-linecap="round"/>
  <circle cx="558" cy="234" r="5" fill="#FFDBA6"/>

  <!-- 悬浮的信 -->
  <g transform="translate(412 436) rotate(-10)">
    <rect x="-10" y="-3" width="186" height="118" rx="8" fill="#FFB560" opacity="0.24" filter="url(#midnight-glow)"/>
    <rect width="170" height="104" rx="6" fill="url(#ml-paper)"/>
    <path d="M0 6 L85 62 L170 6" fill="none" stroke="#B48663" stroke-width="2"/>
    <path d="M0 98 L55 56 M170 98 L115 56" fill="none" stroke="#D3B28C" stroke-width="2"/>
    <circle cx="85" cy="65" r="12" fill="#F25A36"/>
    <circle cx="85" cy="65" r="18" fill="none" stroke="#F25A36" stroke-width="1.5" opacity="0.5"/>
    <path d="M85 57 L85 73 M79 63 L85 69 L91 63" fill="none" stroke="#FFE9D7" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>
  </g>
  <g opacity="0.55" fill="#FFE6BF">
    <g transform="translate(286 224) rotate(-18)"><rect width="56" height="34" rx="3"/><path d="M0 2 L28 20 L56 2" fill="none" stroke="#B78561" stroke-width="1.5"/></g>
    <g transform="translate(118 375) rotate(16)"><rect width="72" height="44" rx="4"/><path d="M0 2 L36 26 L72 2" fill="none" stroke="#B78561" stroke-width="1.5"/></g>
    <g transform="translate(590 388) rotate(13)"><rect width="50" height="31" rx="3"/><path d="M0 2 L25 18 L50 2" fill="none" stroke="#B78561" stroke-width="1.5"/></g>
    <g transform="translate(640 190) rotate(-22)"><rect width="38" height="24" rx="2"/><path d="M0 2 L19 14 L38 2" fill="none" stroke="#B78561" stroke-width="1.5"/></g>
  </g>

  <!-- 吊灯与光 -->
  <path d="M134 0 V390" stroke="#222235" stroke-width="3"/>
  <path d="M82 470 L188 470 L162 390 L108 390 Z" fill="#D27B42"/>
  <path d="M92 460 L178 460 L160 396 L110 396 Z" fill="#F5BC73"/>
  <ellipse cx="135" cy="470" rx="53" ry="11" fill="#FFE5A5"/>
  <circle cx="135" cy="472" r="24" fill="#FFF2C9" opacity="0.9"/>
  <path d="M82 472 L-20 760 L335 760 L188 472 Z" fill="#FFCE85" opacity="0.08"/>
  <circle cx="138" cy="590" r="240" fill="url(#ml-warm)" opacity="0.28"/>

  <!-- 书桌与人物 -->
  <rect x="0" y="742" width="720" height="230" fill="url(#ml-desk)"/>
  <rect x="0" y="742" width="720" height="7" fill="#835D52" opacity="0.75"/>
  <path d="M258 780 C246 680 282 641 330 641 C392 641 424 694 414 780 Z" fill="#12182C"/>
  <path d="M380 661 C410 690 411 732 396 772" fill="none" stroke="#E09B63" stroke-width="4" opacity="0.7" stroke-linecap="round"/>
  <circle cx="328" cy="602" r="39" fill="#11172A"/>
  <circle cx="356" cy="564" r="19" fill="#11172A"/>
  <path d="M335 566 C362 564 378 586 370 607" fill="none" stroke="#D28F5E" stroke-width="3" opacity="0.65"/>
  <path d="M301 582 C308 567 323 560 339 563" fill="none" stroke="#24304B" stroke-width="4" opacity="0.7" stroke-linecap="round"/>
  <path d="M350 715 C385 678 422 655 454 651" fill="none" stroke="#12182C" stroke-width="35" stroke-linecap="round"/>
  <path d="M392 684 C410 668 430 657 452 651" fill="none" stroke="#D39364" stroke-width="3" opacity="0.55" stroke-linecap="round"/>
  <g transform="translate(424 612) rotate(7)">
    <rect width="92" height="62" rx="4" fill="#FFE9C6"/>
    <path d="M0 4 L46 37 L92 4" fill="none" stroke="#B48663" stroke-width="2"/>
    <circle cx="46" cy="38" r="6" fill="#F25A36"/>
  </g>
  <path d="M180 744 H264 M188 744 L198 960 H250 L262 744" fill="none" stroke="#121827" stroke-width="0"/>
  <rect x="184" y="745" width="24" height="215" fill="#131828"/>
  <rect x="264" y="745" width="16" height="215" fill="#101524"/>
  <rect x="150" y="660" width="160" height="24" rx="5" fill="#9C6547"/>
  <rect x="160" y="636" width="136" height="24" rx="5" fill="#D8B386"/>
  <rect x="170" y="613" width="118" height="23" rx="5" fill="#5D6A7E"/>
  <rect x="101" y="590" width="58" height="70" rx="13" fill="#25314B"/>
  <rect x="94" y="590" width="72" height="11" rx="5.5" fill="#6B7F9B"/>
  <path d="M116 583 C104 563 132 559 120 539 M140 581 C128 563 153 556 142 540" fill="none" stroke="#D5D7E1" stroke-width="3" opacity="0.35" stroke-linecap="round"/>
  <path d="M612 742 V645 M612 680 C638 654 667 660 674 674 C656 698 630 695 612 680 M612 706 C588 680 566 684 555 699 C575 721 597 717 612 706" fill="none" stroke="#122E31" stroke-width="5" fill-opacity="0"/>
  <path d="M612 680 C640 652 670 662 676 676 C655 699 628 695 612 680 Z" fill="#1D4A45"/>
  <path d="M612 706 C588 680 564 687 554 701 C574 722 598 717 612 706 Z" fill="#173D3B"/>
  <rect x="588" y="741" width="48" height="70" rx="10" fill="#6F4146"/>
  <rect x="582" y="737" width="60" height="11" rx="5" fill="#A66862"/>
  <rect x="560" y="890" width="245" height="70" fill="#0A0D17" opacity="0.5"/>
  `,
);

/* ------------------------------------------------------------------ */
/* 02 · 雾都楼阁                                                       */
/* ------------------------------------------------------------------ */
posters['fog-changan'] = wrap(
  'fog',
  `
  <linearGradient id="fc-bg" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#071C20"/><stop offset="0.52" stop-color="#174345"/><stop offset="1" stop-color="#071619"/>
  </linearGradient>
  <linearGradient id="fc-mountain" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#1C5656"/><stop offset="1" stop-color="#0C2B2D"/>
  </linearGradient>
  <radialGradient id="fc-moon" cx="0.42" cy="0.4" r="0.7">
    <stop offset="0" stop-color="#F5F0D2"/><stop offset="1" stop-color="#AEC9BA"/>
  </radialGradient>
  <linearGradient id="fc-gold" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#FFD889"/><stop offset="1" stop-color="#D88D43"/>
  </linearGradient>
  <radialGradient id="fc-warm" cx="0.5" cy="0.5" r="0.5">
    <stop offset="0" stop-color="#FFCB7A" stop-opacity="0.8"/><stop offset="1" stop-color="#FF9B45" stop-opacity="0"/>
  </radialGradient>
  `,
  `
  <rect width="720" height="960" fill="url(#fc-bg)"/>
  ${stars([[80, 96, 1.6, 0.6], [170, 180, 1.2, 0.45], [270, 82, 1.7, 0.6], [380, 150, 1.2, 0.4], [650, 120, 1.4, 0.5], [620, 310, 1.2, 0.4]])}
  <circle cx="536" cy="168" r="130" fill="#C9E4D5" opacity="0.22" filter="url(#fog-glow)"/>
  <circle cx="536" cy="168" r="98" fill="url(#fc-moon)"/>
  <circle cx="505" cy="137" r="22" fill="#7D9F98" opacity="0.14"/>
  <circle cx="566" cy="194" r="16" fill="#7D9F98" opacity="0.13"/>
  <path d="M34 520 L138 428 L194 467 L296 360 L390 443 L470 390 L555 459 L646 379 L720 442 L720 720 L0 720 Z" fill="#194648" opacity="0.75"/>
  <path d="M0 570 L84 501 L175 540 L275 448 L365 528 L470 488 L590 557 L720 495 L720 760 L0 760 Z" fill="url(#fc-mountain)"/>
  <g opacity="0.5" fill="#B7D5CC">
    <ellipse cx="140" cy="560" rx="220" ry="30" filter="url(#fog-blur)"/>
    <ellipse cx="590" cy="610" rx="250" ry="34" filter="url(#fog-blur)"/>
    <ellipse cx="300" cy="675" rx="310" ry="26" filter="url(#fog-blur)"/>
  </g>

  <!-- 楼阁 -->
  <g>
    <path d="M320 228 V276" stroke="#B18A55" stroke-width="5"/>
    <circle cx="320" cy="224" r="8" fill="#D6B476"/>
    <path d="M260 305 Q320 286 380 305 L356 320 H284 Z" fill="#23494A" stroke="#9A7A4D" stroke-width="2"/>
    <rect x="292" y="318" width="56" height="46" fill="#112C2F"/>
    <rect x="304" y="329" width="10" height="19" rx="4" fill="#FFC96D"/>
    <rect x="326" y="329" width="10" height="19" rx="4" fill="#FFC96D"/>
    <path d="M226 365 Q320 339 414 365 L388 389 H252 Z" fill="#22494A" stroke="#A28758" stroke-width="2"/>
    <path d="M242 366 Q320 346 398 366" fill="none" stroke="#7E9B87" stroke-width="3" opacity="0.5"/>
    <rect x="270" y="386" width="100" height="55" fill="#102C30"/>
    ${[286, 311, 336, 358].map((x) => `<rect x="${x}" y="401" width="10" height="22" rx="4" fill="#FFC96D" opacity="0.95"/>`).join('')}
    <path d="M196 438 Q320 405 444 438 L414 464 H226 Z" fill="#22494A" stroke="#A28758" stroke-width="2"/>
    <rect x="246" y="460" width="148" height="68" fill="#102A2D"/>
    ${[264, 295, 326, 357].map((x) => `<rect x="${x}" y="477" width="12" height="27" rx="5" fill="#FFC96D" opacity="0.95"/>`).join('')}
    <path d="M170 526 Q320 486 470 526 L432 557 H208 Z" fill="#204648" stroke="#A28758" stroke-width="2"/>
    <rect x="220" y="553" width="200" height="85" fill="#0E272A"/>
    ${[241, 274, 307, 340, 373].map((x) => `<rect x="${x}" y="573" width="13" height="31" rx="5" fill="#FFC96D" opacity="0.92"/>`).join('')}
    <path d="M134 642 Q320 588 506 642 L456 680 H184 Z" fill="#1F4345" stroke="#A28758" stroke-width="2"/>
    <path d="M162 638 Q320 598 478 638" fill="none" stroke="#8BA28B" stroke-width="3" opacity="0.45"/>
    <rect x="206" y="678" width="228" height="22" fill="#0D2326"/>
  </g>
  <circle cx="320" cy="520" r="200" fill="url(#fc-warm)" opacity="0.32"/>
  <!-- 两侧坊市 -->
  <g fill="#0A1D20">
    <rect x="18" y="652" width="116" height="112"/>
    <path d="M2 652 Q76 612 150 652 L133 671 H19 Z" fill="#173A3B"/>
    <rect x="576" y="626" width="138" height="140"/>
    <path d="M550 626 Q646 578 738 626 L708 650 H580 Z" fill="#173A3B"/>
  </g>
  ${[[44, 683], [86, 683], [612, 656], [655, 656], [688, 690]].map(([x, y]) => `<rect x="${x}" y="${y}" width="11" height="19" rx="4" fill="#FFC36B" opacity="0.8"/>`).join('')}
  <path d="M0 724 Q300 680 720 724 V960 H0 Z" fill="#061417"/>
  <path d="M394 846 Q570 764 720 790 V960 H352 Z" fill="#081B1D"/>
  <path d="M396 846 Q580 772 720 798" fill="none" stroke="#7F6846" stroke-width="5" opacity="0.75"/>
  <path d="M408 865 Q580 795 720 820" fill="none" stroke="#213E3D" stroke-width="2" opacity="0.8"/>
  <path d="M0 874 Q164 814 342 866 V960 H0 Z" fill="#07171A"/>
  <path d="M0 874 Q164 818 342 868" fill="none" stroke="#755E40" stroke-width="4" opacity="0.65"/>

  <!-- 白狐 -->
  <g transform="translate(484 606) scale(1.15)">
    <path d="M56 157 C122 156 164 112 156 68 C150 38 125 26 108 42 C96 54 105 69 119 67 C136 64 135 99 104 119 C81 134 56 135 35 137 Z" fill="#DCE8DF" opacity="0.95"/>
    <path d="M43 82 C25 112 25 150 48 164 H103 C95 137 93 110 80 84 Z" fill="#E7EFE5"/>
    <circle cx="47" cy="69" r="28" fill="#E9F0E5"/>
    <path d="M24 53 L20 20 L47 43 Z" fill="#E9F0E5"/>
    <path d="M53 42 L74 21 L75 55 Z" fill="#E9F0E5"/>
    <path d="M27 49 L25 31 L40 43 Z" fill="#D29B70"/>
    <path d="M58 43 L72 30 L73 50 Z" fill="#D29B70"/>
    <path d="M20 68 L-16 77 L23 86 Z" fill="#E9F0E5"/>
    <circle cx="34" cy="65" r="3.6" fill="#102D30"/>
    <path d="M27 59 Q34 55 41 60" fill="none" stroke="#8E8D77" stroke-width="2" stroke-linecap="round"/>
    <circle cx="-14" cy="77" r="3.5" fill="#102D30"/>
    <path d="M21 89 Q32 95 44 89" fill="none" stroke="#A2ACA0" stroke-width="2" stroke-linecap="round"/>
    <path d="M88 99 C94 117 92 140 103 159" fill="none" stroke="#B9CBC1" stroke-width="4" opacity="0.65" stroke-linecap="round"/>
    <path d="M61 133 L60 162 M85 132 L86 162" stroke="#CBD9D0" stroke-width="11" stroke-linecap="round"/>
  </g>
  <circle cx="447" cy="682" r="4" fill="#D9F878"/>
  <g opacity="0.9">
    <path d="M548 780 V728" stroke="#B47D52" stroke-width="4"/>
    <ellipse cx="548" cy="798" rx="38" ry="50" fill="#E6A14D"/>
    <ellipse cx="548" cy="798" rx="26" ry="38" fill="#FFD083" opacity="0.8"/>
    <rect x="532" y="716" width="32" height="11" rx="3" fill="#8D5736"/>
    <rect x="532" y="848" width="32" height="9" rx="3" fill="#8D5736"/>
    <path d="M548 858 V900 M540 900 V878 M556 900 V878" stroke="#B0472D" stroke-width="4" stroke-linecap="round"/>
  </g>
  <!-- 飞鸟 -->
  ${[[280, 236, 0.8], [310, 265, 0.55], [250, 280, 0.6]].map(([x, y, s]) => `<path d="M${x} ${y} q8 -9 16 0 q8 -9 16 0" transform="scale(${s})" fill="none" stroke="#C6D4C2" stroke-width="2.6" stroke-linecap="round" opacity="0.6"/>`).join('')}
  <!-- 近景雾 -->
  <ellipse cx="340" cy="726" rx="390" ry="42" fill="#C9E7DC" opacity="0.12" filter="url(#fog-blur)"/>
  <ellipse cx="80" cy="800" rx="260" ry="34" fill="#BFE3D8" opacity="0.09" filter="url(#fog-blur)"/>
  `,
);

/* ------------------------------------------------------------------ */
/* 03 · 落日星环                                                       */
/* ------------------------------------------------------------------ */
posters['sunset-space'] = wrap(
  'sunset',
  `
  <linearGradient id="ss-sky" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#140F33"/><stop offset="0.32" stop-color="#4F2469"/><stop offset="0.58" stop-color="#C54662"/><stop offset="0.77" stop-color="#FF8A4F"/><stop offset="1" stop-color="#FFC16E"/>
  </linearGradient>
  <linearGradient id="ss-sun" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#FFF1A8"/><stop offset="0.55" stop-color="#FFA154"/><stop offset="1" stop-color="#FF5B47"/>
  </linearGradient>
  <linearGradient id="ss-ground" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#291742"/><stop offset="1" stop-color="#0C0A1C"/>
  </linearGradient>
  <linearGradient id="ss-sea" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#FF9C64" stop-opacity="0.55"/><stop offset="0.35" stop-color="#9D3E61" stop-opacity="0.5"/><stop offset="1" stop-color="#241336" stop-opacity="0"/>
  </linearGradient>
  `,
  `
  <rect width="720" height="960" fill="url(#ss-sky)"/>
  ${stars([[64, 80, 1.8], [140, 150, 1.2, 0.6], [240, 70, 1.4, 0.75], [346, 135, 1, 0.5], [450, 65, 1.6], [592, 110, 1.3, 0.75], [650, 200, 1.1, 0.55], [88, 260, 1.3, 0.45], [520, 300, 1.2, 0.5], [390, 215, 1.4, 0.6]])}
  <!-- 带环行星 -->
  <g transform="translate(132 142) rotate(-24)">
    <ellipse rx="64" ry="18" fill="none" stroke="#FFD2A6" stroke-width="6" opacity="0.55"/>
    <circle r="34" fill="#EFB26D"/>
    <circle r="34" fill="url(#sunset-sun)" opacity="0.45"/>
    <path d="M-50 0 H50" stroke="#7B3C65" stroke-width="5" opacity="0.6"/>
    <path d="M0 -48 V-28 M0 48 V28" stroke="#FFD2A6" stroke-width="4" opacity="0.75"/>
  </g>
  <!-- 巨大落日 -->
  <circle cx="386" cy="622" r="276" fill="#FF9A5A" opacity="0.25" filter="url(#sunset-glow)"/>
  <circle cx="386" cy="622" r="218" fill="url(#ss-sun)"/>
  <g fill="#7F2C64" opacity="0.62">
    <rect x="160" y="646" width="452" height="10" rx="5"/>
    <rect x="160" y="675" width="452" height="14" rx="7"/>
    <rect x="160" y="710" width="452" height="18" rx="9"/>
    <rect x="160" y="750" width="452" height="22" rx="11"/>
  </g>
  <!-- 星环轨道 -->
  <path d="M40 690 Q360 510 690 596" fill="none" stroke="#FFE0B4" stroke-width="2.2" opacity="0.5"/>
  <path d="M72 748 Q382 618 694 682" fill="none" stroke="#FFE0B4" stroke-width="1.2" opacity="0.38" stroke-dasharray="4 12"/>
  <circle cx="602" cy="590" r="5" fill="#FFE6C4"/>
  <circle cx="148" cy="652" r="8" fill="#FFD3A6"/>
  <circle cx="130" cy="644" r="2" fill="#FFD3A6" opacity="0.6"/>
  <!-- 海面 -->
  <rect x="0" y="742" width="720" height="218" fill="url(#ss-sea)"/>
  <g stroke="#FFD1A6" stroke-linecap="round" opacity="0.55">
    <path d="M80 784 H136 M180 798 H250 M438 788 H520 M566 810 H634" stroke-width="2"/>
    <path d="M50 822 H104 M276 838 H352 M470 830 H548" stroke-width="1.6" opacity="0.7"/>
    <path d="M112 856 H180 M572 854 H622" stroke-width="1.2" opacity="0.5"/>
  </g>
  <!-- 云鲸 -->
  <g transform="translate(256 300)" opacity="0.22">
    <path d="M0 26 C26 -8 92 -16 130 8 C150 20 160 24 176 20 C168 34 170 44 184 54 C158 52 148 48 128 60 C88 86 28 76 0 26 Z" fill="#FFE9D6"/>
    <path d="M70 52 Q150 60 184 54" fill="none" stroke="#8B3A66" stroke-width="2"/>
    <circle cx="36" cy="30" r="4" fill="#5A2A61"/>
  </g>
  ${[[250, 300, 4], [274, 322, 3], [232, 340, 2.4], [290, 358, 2]].map(([x, y, r]) => `<circle cx="${x}" cy="${y}" r="${r}" fill="#FFD7AA" opacity="0.35"/>`).join('')}

  <!-- 地表 -->
  <path d="M0 810 Q120 770 248 810 Q370 850 470 820 L720 760 V960 H0 Z" fill="url(#ss-ground)"/>
  <path d="M430 836 Q560 742 720 692 V960 H360 Z" fill="#120D27"/>
  <path d="M430 836 Q560 748 720 700" fill="none" stroke="#B47172" stroke-width="3" opacity="0.45"/>
  <ellipse cx="150" cy="876" rx="78" ry="13" fill="#34204A" opacity="0.8"/>
  <ellipse cx="102" cy="902" rx="36" ry="8" fill="#26163B"/>
  <ellipse cx="610" cy="865" rx="32" ry="7" fill="#2E1B45"/>
  <!-- 宇航员 -->
  <g transform="translate(475 700)">
    <ellipse cx="62" cy="168" rx="72" ry="11" fill="#050611" opacity="0.55"/>
    <rect x="62" y="84" width="46" height="62" rx="13" fill="#C5B5B3"/>
    <rect x="70" y="92" width="14" height="30" rx="6" fill="#FF8A5A" opacity="0.8"/>
    <path d="M34 102 Q24 126 35 156 L69 156 L70 116 Q62 91 34 102 Z" fill="#E9D8CE"/>
    <path d="M61 114 Q93 122 113 152 L139 146 Q127 106 86 92 Z" fill="#F3E3D8"/>
    <circle cx="42" cy="78" r="29" fill="#F7E8DA"/>
    <circle cx="35" cy="79" r="21" fill="#1B1A36"/>
    <path d="M19 70 Q27 56 43 58" fill="none" stroke="#FFC594" stroke-width="4" stroke-linecap="round"/>
    <path d="M36 114 Q58 110 78 120" fill="none" stroke="#B8897F" stroke-width="2.5" opacity="0.65"/>
    <path d="M82 100 Q70 112 72 130" fill="none" stroke="#D6A090" stroke-width="3" opacity="0.5"/>
    <path d="M136 147 L150 149 L150 160 L133 158 Z" fill="#F3E3DA"/>
    <path d="M43 156 L36 164 H83 L74 156 Z" fill="#C9B6B2"/>
  </g>
  <!-- 小机器人 -->
  <g transform="translate(180 810)">
    <ellipse cx="26" cy="62" rx="38" ry="7" fill="#090916" opacity="0.6"/>
    <line x1="28" y1="0" x2="28" y2="18" stroke="#E8B46F" stroke-width="3"/>
    <circle cx="28" cy="0" r="5" fill="#FFAB61"/>
    <rect x="0" y="18" width="56" height="34" rx="11" fill="#5A3D5F"/>
    <rect x="8" y="25" width="40" height="15" rx="7" fill="#171127"/>
    <circle cx="21" cy="32" r="4" fill="#FFD071"/>
    <circle cx="37" cy="32" r="4" fill="#FFD071"/>
    <rect x="13" y="50" width="10" height="12" rx="4" fill="#3B2A4D"/>
    <rect x="34" y="50" width="10" height="12" rx="4" fill="#3B2A4D"/>
    <path d="M56 28 L72 22 L71 40 L56 40" fill="#533956"/>
    <circle cx="74" cy="21" r="3" fill="#FFC672"/>
  </g>
  <!-- 前景草 -->
  <g stroke="#080A17" stroke-width="4" stroke-linecap="round" opacity="0.9">
    <path d="M28 960 Q38 900 24 854 M44 960 Q52 894 72 860 M584 960 Q570 908 586 860 M610 960 Q632 896 614 862 M670 960 Q650 892 676 846 M702 960 Q708 918 690 890"/>
  </g>
  `,
);

/* ------------------------------------------------------------------ */
/* 04 · 橘猫午后                                                       */
/* ------------------------------------------------------------------ */
posters['cat-room'] = wrap(
  'cat',
  `
  <linearGradient id="cr-wall" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#F8DB9B"/><stop offset="1" stop-color="#EDA75D"/>
  </linearGradient>
  <linearGradient id="cr-sky" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#6AC7E8"/><stop offset="1" stop-color="#F4D89E"/>
  </linearGradient>
  <linearGradient id="cr-sofa" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#3C9D90"/><stop offset="1" stop-color="#1F6C68"/>
  </linearGradient>
  <linearGradient id="cr-cat" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#F6A651"/><stop offset="1" stop-color="#DD732B"/>
  </linearGradient>
  <pattern id="cr-floor" width="140" height="80" patternUnits="userSpaceOnUse" patternTransform="skewX(-34)">
    <rect width="140" height="80" fill="#E9C48E"/>
    <rect width="70" height="40" fill="#D58E60"/>
    <rect x="70" y="40" width="70" height="40" fill="#D58E60"/>
  </pattern>
  `,
  `
  <rect width="720" height="960" fill="url(#cr-wall)"/>
  <path d="M0 0 H720 V360 L0 520 Z" fill="#FFE8B6" opacity="0.2"/>

  <!-- 窗与光 -->
  <rect x="412" y="84" width="252" height="288" rx="18" fill="url(#cr-sky)" stroke="#FFF7E4" stroke-width="14"/>
  <path d="M538 84 V372 M412 228 H664" stroke="#FFF7E4" stroke-width="10"/>
  <circle cx="596" cy="152" r="32" fill="#FFF4C8" opacity="0.92"/>
  <g fill="#FFFDF6" opacity="0.9">
    <circle cx="462" cy="310" r="30"/><circle cx="492" cy="296" r="39"/><circle cx="524" cy="312" r="28"/><rect x="448" y="310" width="90" height="30" rx="15"/>
  </g>
  <path d="M352 96 Q320 170 372 238 Q334 310 360 392 L402 392 L402 96 Z" fill="#FFF4DA" opacity="0.82"/>
  <path d="M360 100 Q344 170 378 236" fill="none" stroke="#DAB77B" stroke-width="4" opacity="0.65"/>
  <path d="M418 372 L720 372 L720 960 H250 Z" fill="#FFF4C8" opacity="0.13"/>

  <!-- 墙上挂画 -->
  <g transform="translate(84 120)">
    <rect width="102" height="128" rx="8" fill="#FFF4DE" stroke="#C5854F" stroke-width="8"/>
    <circle cx="51" cy="62" r="27" fill="#F1A452"/>
    <path d="M27 48 L31 21 L50 40 Z M52 40 L72 21 L75 50 Z" fill="#F1A452"/>
    <circle cx="41" cy="64" r="3.5" fill="#4D2A19"/><circle cx="62" cy="64" r="3.5" fill="#4D2A19"/>
    <path d="M46 74 Q52 80 58 74" fill="none" stroke="#4D2A19" stroke-width="2.5" stroke-linecap="round"/>
  </g>
  <g transform="translate(218 164) rotate(4)">
    <rect width="78" height="96" rx="7" fill="#FFF4DE" stroke="#C5854F" stroke-width="7"/>
    <path d="M24 62 C10 44 26 26 39 42 C52 26 68 44 54 62 L39 77 Z" fill="#E97552"/>
  </g>
  <g transform="translate(90 284) rotate(-4)">
    <rect width="132" height="52" rx="8" fill="#2B7E76"/>
    <path d="M22 28 H110 M34 18 V38 M55 18 V38 M76 18 V38 M97 18 V38" stroke="#B9E2CC" stroke-width="3" stroke-linecap="round" opacity="0.6"/>
  </g>
  <!-- 绿植 -->
  <g transform="translate(42 442)">
    <path d="M34 154 Q28 82 52 0 M38 116 Q4 80 -12 48 M40 82 Q74 46 94 24" fill="none" stroke="#255B42" stroke-width="7" stroke-linecap="round"/>
    <ellipse cx="-4" cy="48" rx="38" ry="19" fill="#34765A" transform="rotate(-34 -4 48)"/>
    <ellipse cx="24" cy="54" rx="38" ry="18" fill="#3D8968" transform="rotate(-68 24 54)"/>
    <ellipse cx="62" cy="31" rx="37" ry="18" fill="#2F7254" transform="rotate(-24 62 31)"/>
    <ellipse cx="73" cy="72" rx="34" ry="16" fill="#4F9A72" transform="rotate(22 73 72)"/>
    <ellipse cx="5" cy="93" rx="36" ry="17" fill="#43876B" transform="rotate(12 5 93)"/>
    <ellipse cx="49" cy="121" rx="33" ry="16" fill="#337758" transform="rotate(-18 49 121)"/>
    <path d="M6 146 H76 L65 236 H17 Z" fill="#D1714B"/>
    <rect x="1" y="140" width="80" height="15" rx="6" fill="#E28B61"/>
    <path d="M19 161 L28 236 M64 161 L54 236" stroke="#AF533A" stroke-width="4" opacity="0.55"/>
  </g>

  <!-- 地板 -->
  <rect x="0" y="650" width="720" height="310" fill="url(#cr-floor)"/>
  <rect x="0" y="646" width="720" height="12" fill="#9C6B4A" opacity="0.35"/>
  <ellipse cx="360" cy="842" rx="314" ry="114" fill="#F8E2B4" opacity="0.55"/>
  <ellipse cx="360" cy="842" rx="286" ry="96" fill="none" stroke="#B16D4B" stroke-width="4" stroke-dasharray="20 14" opacity="0.45"/>

  <!-- 沙发 -->
  <g transform="translate(68 454)">
    <rect x="28" y="32" width="530" height="202" rx="74" fill="url(#cr-sofa)"/>
    <rect x="14" y="164" width="554" height="128" rx="54" fill="#2B8178"/>
    <rect x="-18" y="126" width="102" height="170" rx="46" fill="#236B65"/>
    <rect x="530" y="126" width="102" height="170" rx="46" fill="#236B65"/>
    <rect x="36" y="186" width="242" height="76" rx="32" fill="#368E83"/>
    <rect x="282" y="186" width="244" height="76" rx="32" fill="#389286"/>
    <rect x="21" y="42" width="256" height="144" rx="58" fill="#369488"/>
    <rect x="290" y="42" width="256" height="144" rx="58" fill="#338E83"/>
    <rect x="0" y="284" width="18" height="40" rx="5" fill="#3F2E28"/>
    <rect x="556" y="284" width="18" height="40" rx="5" fill="#3F2E28"/>
    <g transform="translate(472 46) rotate(8)">
      <rect width="92" height="84" rx="22" fill="#E97A5B"/>
      <path d="M20 54 Q46 24 72 54" fill="none" stroke="#FFD3B5" stroke-width="4" opacity="0.8" stroke-linecap="round"/>
      <circle cx="46" cy="54" r="8" fill="#FFD3B5" opacity="0.85"/>
    </g>
    <g transform="translate(38 72) rotate(-8)">
      <rect width="86" height="76" rx="20" fill="#F5E4BC"/>
      <path d="M18 48 Q43 22 68 48 Q43 66 18 48 Z" fill="#E4A45F" opacity="0.8"/>
      <circle cx="42" cy="44" r="5" fill="#7A4B2B"/>
    </g>
  </g>

  <!-- 橘猫 -->
  <g transform="translate(252 462)">
    <ellipse cx="170" cy="170" rx="160" ry="18" fill="#164A49" opacity="0.35"/>
    <path d="M288 122 C372 126 414 88 390 22" fill="none" stroke="#E37E33" stroke-width="42" stroke-linecap="round"/>
    <path d="M392 48 C393 31 391 19 384 8" fill="none" stroke="#FFE3B2" stroke-width="34" stroke-linecap="round"/>
    <ellipse cx="174" cy="105" rx="158" ry="78" fill="url(#cr-cat)"/>
    <path d="M140 36 Q152 68 140 96 M194 32 Q207 62 196 92 M244 38 Q258 68 246 98" fill="none" stroke="#BC5C23" stroke-width="13" opacity="0.8" stroke-linecap="round"/>
    <ellipse cx="55" cy="64" rx="64" ry="58" fill="#F4A34F"/>
    <path d="M8 32 L2 -18 Q33 -10 47 22 Z" fill="#F4A34F"/>
    <path d="M65 20 Q92 -12 112 24 L87 48 Z" fill="#F4A34F"/>
    <path d="M10 22 L10 -1 L29 19 Z" fill="#F7C7A0"/>
    <path d="M79 21 Q92 6 101 26 L84 37 Z" fill="#F7C7A0"/>
    <path d="M44 9 Q54 28 45 48 M75 10 Q84 28 77 46" fill="none" stroke="#B65A22" stroke-width="8" stroke-linecap="round" opacity="0.86"/>
    <ellipse cx="52" cy="78" rx="24" ry="17" fill="#FFE3B8"/>
    <ellipse cx="91" cy="79" rx="18" ry="14" fill="#FFE3B8" opacity="0.85"/>
    <path d="M30 65 Q42 73 53 65 M74 65 Q85 73 96 65" fill="none" stroke="#5D3520" stroke-width="5" stroke-linecap="round"/>
    <path d="M59 80 L68 85 L60 90 Z" fill="#D36E54"/>
    <path d="M62 90 Q55 99 48 96 M63 90 Q71 99 79 95" fill="none" stroke="#8B5738" stroke-width="3" stroke-linecap="round"/>
    <path d="M34 86 L-2 82 M35 93 L1 102 M103 86 L140 78 M103 94 L138 105" fill="none" stroke="#FFE6C2" stroke-width="3" stroke-linecap="round" opacity="0.85"/>
    <path d="M17 128 Q17 154 42 157 H84 Q70 138 62 122 Z" fill="#F3A04C"/>
    <path d="M48 132 L45 157 M68 134 L71 157" stroke="#C66A2A" stroke-width="7" stroke-linecap="round"/>
    <ellipse cx="48" cy="160" rx="27" ry="15" fill="#FFE3B8"/>
    <ellipse cx="81" cy="160" rx="25" ry="15" fill="#FFE3B8"/>
    <path d="M34 156 Q47 164 59 155 M72 156 Q82 164 93 155" fill="none" stroke="#9B6B49" stroke-width="2.5" stroke-linecap="round"/>
    <circle cx="68" cy="165" r="7" fill="#E98972" opacity="0.6"/>
  </g>
  <!-- 小桌与热茶 -->
  <g transform="translate(50 764)">
    <ellipse cx="118" cy="91" rx="154" ry="22" fill="#8A4F37" opacity="0.28"/>
    <ellipse cx="118" cy="26" rx="170" ry="45" fill="#A96446"/>
    <ellipse cx="118" cy="17" rx="170" ry="45" fill="#F2D9A9"/>
    <rect x="216" y="192" width="16" height="-150" fill="#9B5D3D"/>
    <g transform="translate(60 0)">
      <ellipse cx="40" cy="40" rx="48" ry="14" fill="#B56544"/>
      <path d="M4 18 Q8 43 40 45 Q72 43 76 18 Z" fill="#FFF7E6"/>
      <path d="M76 22 Q100 20 88 37 Q82 44 70 38" fill="none" stroke="#FFF7E6" stroke-width="8"/>
      <ellipse cx="40" cy="18" rx="36" ry="9" fill="#7A482D"/>
      <path d="M26 4 C14 -8 38 -14 27 -28 M48 4 C37 -10 62 -16 51 -32" fill="none" stroke="#FFF8E8" stroke-width="3" opacity="0.7" stroke-linecap="round"/>
    </g>
    <g transform="translate(164 10)">
      <ellipse cx="32" cy="32" rx="36" ry="11" fill="#4E8F86"/>
      <path d="M2 15 Q6 36 32 38 Q58 36 62 15 Z" fill="#B8DED1"/>
    </g>
  </g>
  <!-- 爪印 -->
  <g fill="#9C623F" opacity="0.35">
    <circle cx="622" cy="720" r="11"/><circle cx="600" cy="700" r="6"/><circle cx="618" cy="690" r="6"/><circle cx="637" cy="692" r="6"/><circle cx="651" cy="709" r="6"/>
    <circle cx="668" cy="830" r="10" opacity="0.7"/><circle cx="646" cy="813" r="5"/><circle cx="665" cy="803" r="5"/><circle cx="684" cy="808" r="5"/><circle cx="694" cy="825" r="5"/>
  </g>
  `,
);

/* ------------------------------------------------------------------ */
/* 05 · 霓虹义体                                                       */
/* ------------------------------------------------------------------ */
posters['cyber-heart'] = wrap(
  'cyber',
  `
  <linearGradient id="ch-bg" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#050918"/><stop offset="0.55" stop-color="#101C3B"/><stop offset="1" stop-color="#070A19"/>
  </linearGradient>
  <linearGradient id="ch-metal" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#35527A"/><stop offset="0.45" stop-color="#13233D"/><stop offset="1" stop-color="#0A1428"/>
  </linearGradient>
  <linearGradient id="ch-body" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#213B60"/><stop offset="1" stop-color="#0A152B"/>
  </linearGradient>
  <linearGradient id="ch-heart" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#FF72C8"/><stop offset="0.55" stop-color="#FF3D91"/><stop offset="1" stop-color="#FF8A3C"/>
  </linearGradient>
  <radialGradient id="ch-pink" cx="0.5" cy="0.5" r="0.5">
    <stop offset="0" stop-color="#FF3D9B" stop-opacity="0.56"/><stop offset="1" stop-color="#FF3D9B" stop-opacity="0"/>
  </radialGradient>
  <radialGradient id="ch-cyan" cx="0.5" cy="0.5" r="0.5">
    <stop offset="0" stop-color="#37DFF2" stop-opacity="0.36"/><stop offset="1" stop-color="#37DFF2" stop-opacity="0"/>
  </radialGradient>
  <pattern id="ch-scan" width="6" height="6" patternUnits="userSpaceOnUse">
    <rect width="6" height="2" fill="#9CD9F3" opacity="0.06"/>
  </pattern>
  `,
  `
  <rect width="720" height="960" fill="url(#ch-bg)"/>
  <circle cx="360" cy="520" r="390" fill="url(#ch-cyan)" opacity="0.7"/>
  <circle cx="360" cy="746" r="310" fill="url(#ch-pink)"/>
  <!-- 未来都市 -->
  <g opacity="0.8">
    <rect x="0" y="280" width="88" height="680" fill="#0B1730"/>
    <rect x="98" y="384" width="54" height="576" fill="#0D1B37"/>
    <rect x="599" y="330" width="70" height="630" fill="#0B1730"/>
    <rect x="676" y="230" width="44" height="730" fill="#0D1C38"/>
    ${Array.from({ length: 14 }, (_, r) => {
      const y = 320 + r * 43;
      return `<rect x="12" y="${y}" width="50" height="5" fill="${r % 3 === 0 ? '#FF4DA3' : '#35D5EE'}" opacity="${r % 3 === 0 ? 0.6 : 0.35}"/><rect x="616" y="${y + 22}" width="36" height="5" fill="${r % 2 === 0 ? '#35D5EE' : '#FF4DA3'}" opacity="0.42"/>`;
    }).join('')}
    ${[
      [24, 360, '#FF4DA3'], [122, 430, '#35D5EE'], [24, 520, '#35D5EE'], [638, 470, '#35D5EE'], [690, 300, '#FF4DA3'], [692, 580, '#35D5EE'],
    ].map(([x, y, c]) => `<rect x="${x}" y="${y}" width="8" height="70" fill="${c}" opacity="0.38" filter="url(#cyber-blur)"/>`).join('')}
  </g>
  <!-- 全息环 -->
  <g fill="none" stroke="#36DDF1" opacity="0.35">
    <circle cx="360" cy="468" r="230" stroke-width="1.6" stroke-dasharray="3 13"/>
    <circle cx="360" cy="468" r="266" stroke-width="1" stroke-dasharray="40 20 4 20"/>
    <path d="M90 430 H158 M562 430 H630 M360 110 V178 M360 760 V828" stroke-width="2"/>
  </g>
  <g fill="#FF5CAF" opacity="0.9">
    <circle cx="90" cy="430" r="4"/><circle cx="630" cy="430" r="4"/><circle cx="360" cy="110" r="4"/><circle cx="360" cy="828" r="4"/>
  </g>
  <!-- 机械人像 -->
  <g>
    <path d="M156 960 C186 820 262 744 360 744 C458 744 534 820 564 960 Z" fill="url(#ch-body)" stroke="#3D678D" stroke-width="2"/>
    <path d="M250 834 C296 784 424 784 470 834" fill="none" stroke="#4ACDE5" stroke-width="2" opacity="0.5"/>
    <path d="M278 962 C258 894 310 856 360 856 C410 856 462 894 442 962 Z" fill="#0B162C"/>
    <rect x="326" y="658" width="68" height="122" rx="22" fill="#12233F" stroke="#3F688C" stroke-width="2"/>
    <path d="M339 672 V758 M360 664 V768 M381 672 V758" stroke="#389DB6" stroke-width="2" opacity="0.55"/>
    <!-- 头部 -->
    <path d="M245 399 C245 325 299 276 366 276 C439 276 482 324 479 402 L465 527 C455 614 419 666 362 666 C305 666 270 614 258 527 Z" fill="url(#ch-metal)" stroke="#5AA0CA" stroke-width="2"/>
    <path d="M257 380 C267 313 318 287 365 285" fill="none" stroke="#8DD9EE" stroke-width="2.5" opacity="0.55"/>
    <path d="M243 404 L213 420 L225 500 L252 508 Z" fill="#172A47" stroke="#47759B" stroke-width="2"/>
    <path d="M479 404 L511 420 L499 500 L471 508 Z" fill="#172A47" stroke="#47759B" stroke-width="2"/>
    <circle cx="225" cy="460" r="12" fill="none" stroke="#FF4DA3" stroke-width="4"/>
    <path d="M225 448 V472 M213 460 H237" stroke="#FF4DA3" stroke-width="2"/>
    <!-- 面罩与眼 -->
    <path d="M281 444 Q362 420 450 442 L444 495 Q365 474 279 494 Z" fill="#070C1B" stroke="#3A668C" stroke-width="2"/>
    <path d="M301 461 Q327 452 348 462 L344 478 Q322 482 302 478 Z" fill="#FF4DA3"/>
    <path d="M375 462 Q402 452 428 459 L426 478 Q402 478 378 478 Z" fill="#FF4DA3"/>
    <path d="M305 461 L324 457" stroke="#FFD0EB" stroke-width="3" stroke-linecap="round"/>
    <path d="M379 461 L398 457" stroke="#FFD0EB" stroke-width="3" stroke-linecap="round"/>
    <path d="M360 478 V578" stroke="#60819D" stroke-width="3" opacity="0.65"/>
    <path d="M324 579 Q360 592 398 578" fill="none" stroke="#5F8EAA" stroke-width="3" opacity="0.75"/>
    <path d="M299 527 L305 609 M422 527 L415 609" stroke="#3E6385" stroke-width="2" opacity="0.8"/>
    <path d="M278 548 L300 552 M277 574 L302 579 M447 548 L425 552 M448 574 L423 579" stroke="#39D3E8" stroke-width="3" opacity="0.7"/>
    <path d="M330 624 H392" stroke="#239CB7" stroke-width="2.5" opacity="0.6"/>
    <!-- 心与环路 -->
    <circle cx="360" cy="860" r="140" fill="#FF3D9B" opacity="0.2" filter="url(#cyber-glow)"/>
    <g fill="none" stroke="#5BDFF2" opacity="0.6">
      <circle cx="360" cy="858" r="78" stroke-width="2" stroke-dasharray="8 12"/>
      <circle cx="360" cy="858" r="101" stroke-width="1.2" stroke-dasharray="2 16"/>
      <path d="M226 858 H276 M444 858 H494 M360 722 V770 M360 944 V910" stroke-width="2"/>
    </g>
    <g fill="#4DE3F4">
      <circle cx="226" cy="858" r="4"/><circle cx="494" cy="858" r="4"/><circle cx="360" cy="722" r="4"/><circle cx="360" cy="910" r="4"/>
    </g>
    <path d="M360 924 C308 884 282 853 294 818 C305 788 340 798 360 824 C380 798 415 788 426 818 C438 853 412 884 360 924 Z" fill="#FF3D9B" opacity="0.55" filter="url(#cyber-blur)"/>
    <path d="M360 914 C306 872 278 842 291 808 C303 778 338 787 360 814 C382 787 417 778 429 808 C442 842 414 872 360 914 Z" fill="url(#ch-heart)" stroke="#FFD6EC" stroke-width="2"/>
    <path d="M360 814 V887 M319 828 H397 M309 852 H411 M329 876 H391" fill="none" stroke="#6B1748" stroke-width="2.5" opacity="0.55"/>
    <circle cx="360" cy="848" r="15" fill="#160D25" stroke="#FFD6EC" stroke-width="2"/>
    <circle cx="360" cy="848" r="5" fill="#FFE2A8"/>
  </g>
  <!-- 雨丝与芯片 -->
  <g stroke="#71CCE8" stroke-width="1.3" opacity="0.28" stroke-linecap="round">
    <path d="M72 74 L58 146 M146 40 L130 130 M208 92 L194 170 M552 48 L538 122 M608 112 L594 188 M680 52 L662 142 M36 524 L26 592 M668 474 L654 558 M108 706 L94 780 M628 686 L616 756"/>
  </g>
  <g transform="translate(556 638)" opacity="0.7">
    <rect width="94" height="50" rx="8" fill="#0D1A33" stroke="#45D5EB" stroke-width="2"/>
    <path d="M12 16 H50 M12 25 H74 M12 34 H60" stroke="#45D5EB" stroke-width="3" opacity="0.7"/>
    <circle cx="79" cy="17" r="4" fill="#FF4DA3"/>
  </g>
  <rect width="720" height="960" fill="url(#ch-scan)"/>
  `,
);

/* ------------------------------------------------------------------ */
/* 06 · 夏日海风                                                       */
/* ------------------------------------------------------------------ */
posters['summer-sea'] = wrap(
  'summer',
  `
  <linearGradient id="sm-sky" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#409FDB"/><stop offset="0.55" stop-color="#9EDDF1"/><stop offset="1" stop-color="#FFF0CE"/>
  </linearGradient>
  <linearGradient id="sm-sea" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#2C9DBE"/><stop offset="0.45" stop-color="#1486B7"/><stop offset="1" stop-color="#0A4F88"/>
  </linearGradient>
  <linearGradient id="sm-wall" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#F5E6CA"/><stop offset="1" stop-color="#C5B08E"/>
  </linearGradient>
  <linearGradient id="sm-cassette" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#FFF7E7"/><stop offset="1" stop-color="#F6CFA0"/>
  </linearGradient>
  `,
  `
  <rect width="720" height="960" fill="url(#sm-sky)"/>
  <circle cx="595" cy="160" r="148" fill="#FFF5C8" opacity="0.24"/>
  <circle cx="595" cy="160" r="76" fill="#FFF7D7"/>
  <!-- 云 -->
  <g fill="#FFFDF4" opacity="0.93">
    <circle cx="142" cy="218" r="42"/><circle cx="184" cy="188" r="58"/><circle cx="238" cy="204" r="48"/><circle cx="280" cy="228" r="36"/><rect x="100" y="216" width="226" height="52" rx="26"/>
  </g>
  <g fill="#FFFDF4" opacity="0.72">
    <circle cx="492" cy="294" r="30"/><circle cx="528" cy="276" r="42"/><circle cx="566" cy="294" r="34"/><rect x="462" y="288" width="138" height="40" rx="20"/>
  </g>
  <g fill="#D8F1FC" opacity="0.65">
    <circle cx="56" cy="336" r="26"/><circle cx="93" cy="320" r="33"/><circle cx="128" cy="338" r="25"/><rect x="40" y="334" width="110" height="31" rx="15"/>
  </g>
  <!-- 飞鸟 -->
  <g fill="none" stroke="#2C6B8B" stroke-width="3" stroke-linecap="round" opacity="0.7">
    <path d="M322 170 q10 -10 20 0 q10 -10 20 0 M364 190 q7 -7 14 0 q7 -7 14 0 M274 200 q7 -7 14 0 q7 -7 14 0"/>
  </g>
  <!-- 卡带风筝 -->
  <g transform="translate(90 344) rotate(-12)">
    <path d="M92 140 C180 176 190 238 280 282 C350 316 372 386 348 460" fill="none" stroke="#FFF2D8" stroke-width="2.5" opacity="0.8"/>
    <rect x="-8" y="32" width="226" height="148" rx="24" fill="#083E62" opacity="0.25" filter="url(#summer-blur)"/>
    <rect width="218" height="140" rx="20" fill="url(#sm-cassette)" stroke="#FFFDF7" stroke-width="5"/>
    <rect x="18" y="14" width="182" height="72" rx="12" fill="#FFC47B"/>
    <rect x="42" y="28" width="134" height="40" rx="6" fill="none" stroke="#9D6541" stroke-width="3"/>
    <circle cx="70" cy="99" r="22" fill="#143D5B"/><circle cx="70" cy="99" r="9" fill="#F8E7C5"/>
    <circle cx="148" cy="99" r="22" fill="#143D5B"/><circle cx="148" cy="99" r="9" fill="#F8E7C5"/>
    <path d="M92 96 H126 M68 120 H150" stroke="#9C734F" stroke-width="4" stroke-linecap="round"/>
    <rect x="70" y="72" width="78" height="28" rx="8" fill="#F9E9CE" stroke="#D2A779" stroke-width="2"/>
    <path d="M0 20 Q-46 18 -36 60" fill="none" stroke="#FFF2D8" stroke-width="2.5" opacity="0.8"/>
  </g>
  <!-- 海 -->
  <rect x="0" y="558" width="720" height="250" fill="url(#sm-sea)"/>
  <path d="M0 558 H720" stroke="#FFF1CE" stroke-width="3" opacity="0.55"/>
  <g fill="none" stroke="#C5EFF6" stroke-linecap="round" opacity="0.65">
    <path d="M30 600 Q78 584 128 600 T226 600" stroke-width="3"/>
    <path d="M464 584 Q510 570 558 584 T654 584" stroke-width="2.6"/>
    <path d="M80 648 Q130 632 180 648 T280 648 T380 648" stroke-width="3" opacity="0.7"/>
    <path d="M424 672 Q470 658 516 672 T608 672" stroke-width="2.6" opacity="0.65"/>
    <path d="M0 714 Q58 694 116 714 T232 714" stroke-width="3" opacity="0.55"/>
    <path d="M520 732 Q570 716 620 732 T720 732" stroke-width="2.6" opacity="0.55"/>
  </g>
  <!-- 远岛 -->
  <path d="M0 560 Q66 522 142 548 Q176 560 198 560 Z" fill="#377F94" opacity="0.8"/>
  <path d="M588 558 Q632 532 682 558 Z" fill="#3D8497" opacity="0.65"/>
  <path d="M0 558 H720 V574 H0 Z" fill="#FCE6BB" opacity="0.22"/>
  <!-- 堤岸 -->
  <path d="M0 782 L720 660 V724 L0 872 Z" fill="url(#sm-wall)"/>
  <path d="M0 872 L720 724 V960 H0 Z" fill="#A89578"/>
  <path d="M0 872 L720 724" stroke="#FFF0D3" stroke-width="6" opacity="0.65"/>
  <g stroke="#8A775F" stroke-width="2" opacity="0.36">
    <path d="M78 879 L70 960 M206 850 L204 960 M336 819 L338 960 M468 788 L474 960 M600 757 L612 960"/>
    <path d="M0 902 L720 758 M0 932 L720 798"/>
  </g>
  <!-- 自行车 -->
  <g transform="translate(356 622)" fill="none" stroke-linecap="round" stroke-linejoin="round">
    <circle cx="38" cy="86" r="35" stroke="#183B53" stroke-width="6"/>
    <circle cx="140" cy="68" r="35" stroke="#183B53" stroke-width="6"/>
    <circle cx="38" cy="86" r="29" stroke="#D8EFF2" stroke-width="1.5" opacity="0.6"/>
    <circle cx="140" cy="68" r="29" stroke="#D8EFF2" stroke-width="1.5" opacity="0.6"/>
    <path d="M38 86 L68 42 L104 82 L38 86 M68 42 L84 24 L102 24 M104 82 L118 36 L140 68 M104 82 L98 38 L118 36 M118 36 L140 68 M84 24 H94 M66 42 L72 24 H84" stroke="#E8523C" stroke-width="6"/>
    <path d="M20 142 Q96 156 178 128" stroke="#1A3443" stroke-width="5" opacity="0.25"/>
  </g>
  <!-- 两个人 -->
  <g transform="translate(454 508)">
    <ellipse cx="68" cy="237" rx="102" ry="12" fill="#3E352F" opacity="0.28"/>
    <!-- 男孩 -->
    <path d="M92 102 L116 104 L118 165 L94 166 Z" fill="#F7F0DC"/>
    <path d="M90 160 H120 L124 210 H88 Z" fill="#2E5369"/>
    <path d="M95 210 L108 210 L105 240 L89 240 Z M107 210 L121 210 L124 239 L110 239 Z" fill="#E8B68B"/>
    <rect x="82" y="236" width="28" height="11" rx="5" fill="#F9F1DD"/>
    <rect x="112" y="235" width="28" height="11" rx="5" fill="#F9F1DD"/>
    <path d="M94 110 Q70 132 80 157" fill="none" stroke="#E8B68B" stroke-width="15" stroke-linecap="round"/>
    <path d="M118 112 Q140 138 146 154" fill="none" stroke="#E8B68B" stroke-width="14" stroke-linecap="round"/>
    <circle cx="104" cy="72" r="27" fill="#E8B68B"/>
    <path d="M78 67 Q81 35 110 43 Q132 47 132 68 Q112 53 90 67 Z" fill="#1C2A39"/>
    <!-- 女孩 -->
    <path d="M37 150 C10 206 36 228 68 228 C102 222 112 186 85 150 Z" fill="#FFF6E0"/>
    <path d="M40 154 Q62 165 82 154" fill="none" stroke="#CCB590" stroke-width="2.5"/>
    <path d="M45 228 L44 240 H56 L58 228 M72 228 L76 240 H89 L84 227" fill="#E8B68B"/>
    <path d="M45 103 Q62 86 80 103" fill="#E8B68B"/>
    <circle cx="62" cy="79" r="24" fill="#E8B68B"/>
    <path d="M39 82 Q31 37 66 43 Q94 46 86 85 Q77 70 68 68 Q53 64 39 82 Z" fill="#252335"/>
    <path d="M44 88 Q27 115 45 142" fill="none" stroke="#252335" stroke-width="12" stroke-linecap="round"/>
    <path d="M84 85 Q97 112 79 140" fill="none" stroke="#252335" stroke-width="11" stroke-linecap="round"/>
    <path d="M84 112 Q104 126 112 113" fill="none" stroke="#E8B68B" stroke-width="12" stroke-linecap="round"/>
    <!-- 草帽 -->
    <ellipse cx="62" cy="58" rx="60" ry="15" fill="#F3D28F"/>
    <path d="M35 56 Q38 27 62 25 Q85 28 89 55 Z" fill="#F7DCA7"/>
    <path d="M34 53 Q62 62 90 52" fill="none" stroke="#D46D50" stroke-width="6"/>
  </g>
  <!-- 前景花草 -->
  <g fill="#174C52">
    <path d="M0 960 Q28 896 26 848 Q40 904 50 960 Z"/>
    <path d="M36 960 Q62 890 82 862 Q80 918 76 960 Z"/>
    <path d="M664 960 Q660 900 678 860 Q694 904 694 960 Z"/>
  </g>
  <g fill="#FFEAC0" opacity="0.9">
    <circle cx="27" cy="850" r="7"/><circle cx="82" cy="862" r="6"/><circle cx="678" cy="860" r="6"/><circle cx="710" cy="896" r="5"/>
  </g>
  `,
);

/* ------------------------------------------------------------------ */
/* 07 · 山间灯火                                                       */
/* ------------------------------------------------------------------ */
posters['mountain-inn'] = wrap(
  'inn',
  `
  <linearGradient id="mi-sky" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#F2E6C8"/><stop offset="0.45" stop-color="#DDE0BD"/><stop offset="0.72" stop-color="#B8CBAE"/><stop offset="1" stop-color="#5D836F"/>
  </linearGradient>
  <linearGradient id="mi-lake" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#89AB9D"/><stop offset="1" stop-color="#355F58"/>
  </linearGradient>
  <linearGradient id="mi-bowl" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#F8EAD0"/><stop offset="1" stop-color="#C7B795"/>
  </linearGradient>
  <radialGradient id="mi-warm" cx="0.5" cy="0.5" r="0.5">
    <stop offset="0" stop-color="#FFDC92" stop-opacity="0.9"/><stop offset="1" stop-color="#FFA957" stop-opacity="0"/>
  </radialGradient>
  <linearGradient id="mi-soup" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#F0A252"/><stop offset="1" stop-color="#B75E28"/>
  </linearGradient>
  `,
  `
  <rect width="720" height="960" fill="url(#mi-sky)"/>
  <circle cx="566" cy="134" r="104" fill="#F9B48B" opacity="0.34"/>
  <circle cx="566" cy="134" r="62" fill="#F6A77C" opacity="0.85"/>
  <!-- 远山 -->
  <path d="M0 384 L84 278 L154 338 L250 226 L342 338 L423 280 L528 370 L616 260 L720 364 V650 H0 Z" fill="#A6BFB2" opacity="0.58"/>
  <path d="M0 454 L96 352 L178 413 L280 318 L362 410 L470 340 L568 430 L648 356 L720 422 V690 H0 Z" fill="#6F9384" opacity="0.75"/>
  <path d="M0 514 Q130 440 234 502 Q350 420 468 500 Q589 450 720 506 V690 H0 Z" fill="#426F65"/>
  <!-- 湖面与薄雾 -->
  <rect x="0" y="556" width="720" height="210" fill="url(#mi-lake)"/>
  <g fill="none" stroke="#E0ECDD" opacity="0.42">
    <path d="M44 600 Q120 586 196 600 M500 612 Q584 598 676 612 M112 648 Q210 632 308 648 M438 664 Q532 650 622 664" stroke-width="2.5"/>
  </g>
  <ellipse cx="180" cy="572" rx="230" ry="26" fill="#E7F0E4" opacity="0.25" filter="url(#inn-blur)"/>
  <ellipse cx="560" cy="542" rx="220" ry="26" fill="#EEF3E5" opacity="0.22" filter="url(#inn-blur)"/>

  <!-- 小岛与小馆 -->
  <path d="M214 610 Q290 556 422 564 Q512 568 604 606 Q470 628 350 624 Q268 624 214 610 Z" fill="#2C5148"/>
  <g transform="translate(300 398)">
    <circle cx="140" cy="152" r="166" fill="url(#mi-warm)" opacity="0.48"/>
    <!-- 烟囱与炊烟 -->
    <rect x="196" y="24" width="30" height="76" fill="#52675A"/>
    <rect x="190" y="16" width="42" height="14" rx="4" fill="#304B43"/>
    <g fill="none" stroke="#F7F3E7" stroke-linecap="round" opacity="0.65">
      <path d="M208 6 C180 -20 232 -38 202 -68 C170 -98 226 -112 204 -144" stroke-width="11"/>
    </g>
    <!-- 二楼 -->
    <rect x="102" y="100" width="162" height="72" fill="#E5C692"/>
    <rect x="114" y="116" width="134" height="40" fill="#2A443E"/>
    ${[124, 157, 190, 223].map((x) => `<rect x="${x}" y="122" width="17" height="28" rx="5" fill="#FFD17C"/>`).join('')}
    <path d="M76 104 Q174 66 288 104 L266 123 H96 Z" fill="#24473F"/>
    <path d="M76 104 Q82 92 96 90 Q176 67 268 89 Q282 92 288 104" fill="none" stroke="#92A58C" stroke-width="3" opacity="0.65"/>
    <!-- 一楼 -->
    <rect x="68" y="168" width="236" height="122" fill="#EBD2A2"/>
    <path d="M48 176 Q182 132 318 176 L292 200 H76 Z" fill="#1D403A"/>
    <path d="M48 176 Q54 160 72 159 Q180 128 298 160 Q314 164 318 176" fill="none" stroke="#A3B39A" stroke-width="3.2" opacity="0.6"/>
    <rect x="88" y="198" width="70" height="58" rx="5" fill="#1E3E39"/>
    <path d="M123 198 V256 M88 225 H158" stroke="#D3B47E" stroke-width="4"/>
    <rect x="98" y="207" width="22" height="14" rx="3" fill="#FFD17C"/>
    <rect x="126" y="207" width="22" height="14" rx="3" fill="#FFD17C"/>
    <rect x="98" y="234" width="22" height="14" rx="3" fill="#FFD17C"/>
    <rect x="126" y="234" width="22" height="14" rx="3" fill="#FFD17C"/>
    <rect x="186" y="214" width="82" height="75" rx="5" fill="#2B433A"/>
    <rect x="196" y="223" width="62" height="35" rx="4" fill="#FFCB79"/>
    <path d="M227 224 V257" stroke="#5D4228" stroke-width="4"/>
    <rect x="80" y="264" width="212" height="14" fill="#6E7764"/>
    <path d="M96 278 L90 312 M286 278 L294 312" stroke="#4B4438" stroke-width="7"/>
    <!-- 灯笼 -->
    ${[[84, 191], [290, 191]].map(([x, y]) => `<g transform="translate(${x} ${y})"><line x1="0" y1="-16" x2="0" y2="0" stroke="#4D4938" stroke-width="3"/><ellipse cx="0" cy="15" rx="12" ry="17" fill="#E96642"/><ellipse cx="0" cy="15" rx="6" ry="14" fill="#FFC272" opacity="0.6"/><path d="M0 32 V44" stroke="#D2A259" stroke-width="3"/></g>`).join('')}
  </g>
  <!-- 树 -->
  <g fill="#24493F">
    <path d="M70 610 L96 494 L122 610 Z"/><path d="M78 566 L96 462 L114 566 Z"/>
    <path d="M602 610 L632 480 L660 610 Z"/><path d="M612 556 L632 448 L652 556 Z"/>
    <path d="M674 626 L702 532 L724 626 Z"/>
  </g>
  <g fill="#3C6655">
    <path d="M48 626 L76 544 L104 626 Z"/><path d="M656 646 L680 574 L704 646 Z"/>
  </g>
  <!-- 倒影 -->
  <g opacity="0.24" fill="#FFD78F">
    <rect x="404" y="624" width="86" height="5" rx="2"/><rect x="418" y="640" width="58" height="4" rx="2"/><rect x="428" y="654" width="38" height="3" rx="1.5"/>
  </g>

  <!-- 前景大碗 -->
  <g transform="translate(90 630)">
    <ellipse cx="246" cy="282" rx="225" ry="34" fill="#1B3D38" opacity="0.4"/>
    <!-- 蒸汽 -->
    <g fill="none" stroke="#FFF7E7" stroke-linecap="round" opacity="0.64">
      <path d="M180 140 C148 100 204 78 176 32 C160 4 174 -22 188 -42" stroke-width="12"/>
      <path d="M250 128 C224 90 282 66 252 16 C238 -8 252 -30 266 -48" stroke-width="14"/>
      <path d="M322 142 C294 104 350 80 326 34 C312 10 328 -10 340 -28" stroke-width="11"/>
    </g>
    <!-- 筷子 -->
    <g transform="rotate(-16 360 170)">
      <rect x="306" y="40" width="9" height="240" rx="4.5" fill="#744A32"/>
      <rect x="326" y="34" width="9" height="246" rx="4.5" fill="#8B5C3E"/>
    </g>
    <!-- 碗 -->
    <path d="M32 150 Q72 300 246 310 Q420 300 460 150 Z" fill="url(#mi-bowl)"/>
    <path d="M62 214 Q130 292 246 294 Q360 292 430 214" fill="none" stroke="#355F58" stroke-width="5" opacity="0.6"/>
    <path d="M96 250 Q150 288 196 292 M394 250 Q350 286 310 292" fill="none" stroke="#9B8666" stroke-width="3" opacity="0.4"/>
    <ellipse cx="246" cy="150" rx="214" ry="66" fill="#F9F0DD" stroke="#B9A582" stroke-width="5"/>
    <ellipse cx="246" cy="155" rx="193" ry="51" fill="url(#mi-soup)"/>
    <!-- 面 -->
    <g fill="none" stroke="#FFE4A0" stroke-width="9" stroke-linecap="round">
      <path d="M94 152 C142 116 190 168 242 134 C296 102 340 156 398 128"/>
      <path d="M112 170 C164 142 206 186 260 158 C306 134 350 174 386 154"/>
      <path d="M136 180 C178 156 230 192 278 168 C318 148 350 178 366 166"/>
    </g>
    <!-- 配料 -->
    <ellipse cx="168" cy="140" rx="30" ry="18" fill="#FFF0CC" transform="rotate(-18 168 140)"/>
    <circle cx="168" cy="140" r="12" fill="#F3B447"/>
    <g fill="#346D4B">
      <ellipse cx="300" cy="128" rx="28" ry="12" transform="rotate(-26 300 128)"/>
      <ellipse cx="332" cy="150" rx="26" ry="10" transform="rotate(18 332 150)"/>
    </g>
    <g fill="#9A5735">
      <ellipse cx="248" cy="156" rx="15" ry="9"/><ellipse cx="270" cy="172" rx="14" ry="8"/><ellipse cx="230" cy="176" rx="12" ry="7"/>
    </g>
    <circle cx="132" cy="160" r="7" fill="#E7553A"/><circle cx="346" cy="170" r="6" fill="#E7553A"/>
    <path d="M188 130 Q206 116 228 124 M162 170 Q182 180 202 170" fill="none" stroke="#FFF0CC" stroke-width="4" opacity="0.6"/>
  </g>
  <!-- 萤火 -->
  ${[[38, 748, 5], [652, 726, 4], [614, 818, 5], [86, 868, 3.5], [686, 664, 3.5], [52, 676, 3]].map(([x, y, r]) => `<circle cx="${x}" cy="${y}" r="${r}" fill="#FFE397" opacity="0.85"/><circle cx="${x}" cy="${y}" r="${r * 4}" fill="#FFE397" opacity="0.16"/>`).join('')}
  `,
);

/* ------------------------------------------------------------------ */
/* 08 · 纸月夜空                                                       */
/* ------------------------------------------------------------------ */
posters['paper-moon'] = wrap(
  'paper',
  `
  <linearGradient id="pm-bg" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#09122E"/><stop offset="0.5" stop-color="#253569"/><stop offset="0.8" stop-color="#52386D"/><stop offset="1" stop-color="#271F48"/>
  </linearGradient>
  <linearGradient id="pm-moon" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#FFF2B8"/><stop offset="0.55" stop-color="#F6CB77"/><stop offset="1" stop-color="#D89A4C"/>
  </linearGradient>
  <radialGradient id="pm-glow" cx="0.5" cy="0.5" r="0.5">
    <stop offset="0" stop-color="#FFE4A5" stop-opacity="0.55"/><stop offset="1" stop-color="#FFE4A5" stop-opacity="0"/>
  </radialGradient>
  <linearGradient id="pm-hill" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#202A56"/><stop offset="1" stop-color="#0A102A"/>
  </linearGradient>
  <linearGradient id="pm-hill2" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#111A3B"/><stop offset="1" stop-color="#060A1C"/>
  </linearGradient>
  <radialGradient id="pm-lantern" cx="0.5" cy="0.5" r="0.5">
    <stop offset="0" stop-color="#FFF3C5"/><stop offset="1" stop-color="#FFC05D"/>
  </radialGradient>
  `,
  `
  <rect width="720" height="960" fill="url(#pm-bg)"/>
  ${stars([[48, 86, 1.7], [118, 162, 1.4, 0.6], [198, 68, 1.2], [286, 122, 1.6, 0.8], [352, 50, 1.2, 0.5], [628, 82, 1.7], [688, 170, 1.2, 0.7], [654, 296, 1.4, 0.5], [80, 314, 1.6, 0.7], [160, 414, 1.1, 0.5], [44, 528, 1.4, 0.6], [612, 496, 1.3, 0.65], [696, 572, 1.5, 0.5], [298, 374, 1.1, 0.5], [566, 600, 1.2, 0.5]])}
  <circle cx="452" cy="254" r="270" fill="url(#pm-glow)" opacity="0.85"/>
  <!-- 悬挂月亮的细线 -->
  <path d="M452 0 V104 M452 0 C440 20 470 26 452 45" fill="none" stroke="#D8C7A0" stroke-width="2" opacity="0.45"/>
  <!-- 折纸月亮 -->
  <circle cx="452" cy="256" r="152" fill="url(#pm-moon)"/>
  <g opacity="0.3" fill="none" stroke="#8C5D37" stroke-width="2">
    <path d="M452 104 L516 148 L590 221 L616 312 L562 386 L475 407 L380 360 L323 278 L339 188 L386 132 Z"/>
    <path d="M452 104 L452 256 L590 221 M452 256 L475 407 M452 256 L323 278 M452 256 L339 188 M452 256 L562 386 M452 256 L516 148 M452 256 L386 132 L380 360 M452 256 L616 312"/>
  </g>
  <path d="M521 147 L590 221 L514 233 Z" fill="#FFFFFF" opacity="0.13"/>
  <path d="M380 360 L452 256 L475 407 Z" fill="#7B4F32" opacity="0.12"/>
  <path d="M339 188 L452 256 L323 278 Z" fill="#FFFFFF" opacity="0.08"/>
  <path d="M452 406 V478 M443 478 H461" stroke="#D8A15C" stroke-width="4" opacity="0.7"/>
  <path d="M452 478 L442 520 M452 478 L462 522 M452 478 L452 526" stroke="#E6B360" stroke-width="3" opacity="0.7" stroke-linecap="round"/>
  <!-- 折纸鹤 -->
  ${[
    [540, 404, 1.1, -12, '#F5E1B5'], [592, 350, 0.8, 18, '#F0BE72'], [500, 452, 0.7, 8, '#FFF0C9'], [610, 428, 0.55, -8, '#E9A46B'],
    [224, 320, 1, 24, '#F5E1B5'], [172, 266, 0.7, -15, '#F0BE72'], [136, 358, 0.55, 5, '#FFF0C9'], [70, 242, 0.8, -8, '#F5E1B5'],
    [656, 250, 0.6, 22, '#E9A46B'], [310, 94, 0.62, -18, '#FFF0C9'],
  ].map(([x, y, s, r, c]) => `<g transform="translate(${x} ${y}) rotate(${r}) scale(${s})"><path d="M0 0 L30 -12 L20 12 L12 2 L-18 18 L-4 -4 Z" fill="${c}"/><path d="M0 0 L20 12 L-4 -4" fill="#885C49" opacity="0.36"/><path d="M30 -12 L20 12" stroke="#FFFFFF" stroke-width="1.5" opacity="0.48"/></g>`).join('')}
  <!-- 远山与人家 -->
  <path d="M0 716 Q166 632 344 720 Q500 786 720 676 V960 H0 Z" fill="url(#pm-hill)"/>
  <path d="M0 812 Q186 744 354 804 Q536 868 720 760 V960 H0 Z" fill="url(#pm-hill2)"/>
  <g transform="translate(548 718)">
    <rect x="34" y="66" width="106" height="86" fill="#1C2749"/>
    <path d="M12 72 L86 22 L162 72 Z" fill="#0E1732"/>
    <path d="M12 72 L86 22 L162 72" fill="none" stroke="#56628D" stroke-width="2" opacity="0.5"/>
    <rect x="66" y="96" width="28" height="28" rx="3" fill="#FFD481"/>
    <rect x="100" y="96" width="24" height="26" rx="3" fill="#FFC163"/>
    <path d="M78 96 V124 M112 96 V122 M66 110 H94 M100 109 H124" stroke="#2B2D45" stroke-width="3"/>
    <rect x="122" y="40" width="15" height="38" fill="#2D3B62"/>
    <path d="M96 40 C82 24 110 12 96 -6 C86 -18 94 -30 104 -38" fill="none" stroke="#C3C5D3" stroke-width="7" opacity="0.28" stroke-linecap="round"/>
    <path d="M86 152 V182 M138 152 V176" stroke="#0B1027" stroke-width="7"/>
  </g>
  <g fill="#172343">
    <path d="M0 876 L32 764 L64 876 Z"/><path d="M24 856 L48 742 L74 856 Z"/>
    <path d="M658 960 L688 820 L720 960 Z"/>
  </g>
  <!-- 孩子与纸灯 -->
  <g transform="translate(170 672)">
    <ellipse cx="52" cy="142" rx="64" ry="11" fill="#050817" opacity="0.45"/>
    <path d="M24 84 Q30 126 26 144 L48 144 L50 88 Z" fill="#C9B698"/>
    <path d="M53 82 Q62 124 66 140 L89 135 L76 78 Z" fill="#B7A386"/>
    <rect x="19" y="138" width="31" height="11" rx="5.5" fill="#EED9B4"/>
    <rect x="65" y="131" width="33" height="11" rx="5.5" fill="#EED9B4" transform="rotate(-11 65 131)"/>
    <path d="M24 52 Q23 20 55 15 Q88 19 82 54 L86 84 L20 84 Z" fill="#EDE0C0"/>
    <path d="M28 78 Q52 86 79 77" fill="none" stroke="#B4A181" stroke-width="2.5"/>
    <path d="M42 28 Q55 14 72 24" fill="none" stroke="#DDD0B0" stroke-width="2.5"/>
    <path d="M75 56 Q100 64 120 38" fill="none" stroke="#EDE0C0" stroke-width="16" stroke-linecap="round"/>
    <path d="M60 66 Q42 80 28 68" fill="none" stroke="#EDE0C0" stroke-width="14" stroke-linecap="round"/>
    <circle cx="54" cy="18" r="27" fill="#EBC2A0"/>
    <path d="M27 20 Q22 -12 51 -9 Q79 -12 82 23 Q67 7 50 13 Q35 9 27 20 Z" fill="#1B203B"/>
    <path d="M24 22 Q16 37 28 46" fill="none" stroke="#1B203B" stroke-width="10" stroke-linecap="round"/>
    <path d="M24 65 Q20 74 26 84" fill="none" stroke="#EBC2A0" stroke-width="11" stroke-linecap="round" opacity="0"/>
    <!-- 纸灯 -->
    <path d="M119 40 L134 -40" stroke="#D9B77B" stroke-width="3" stroke-linecap="round"/>
    <g transform="translate(140 -42) rotate(10)">
      <circle cx="0" cy="0" r="70" fill="#FFD37F" opacity="0.24" filter="url(#paper-glow)"/>
      <path d="M0 -34 L26 -10 L15 21 L-15 21 L-26 -10 Z" fill="url(#pm-lantern)" stroke="#A4723F" stroke-width="2"/>
      <path d="M0 -34 L0 21 M-26 -10 L15 21 M26 -10 L-15 21 M-15 21 L0 -5 L15 21" fill="none" stroke="#A4723F" stroke-width="1.6" opacity="0.55"/>
      <circle cx="0" cy="-4" r="24" fill="#FFF2C3" opacity="0.38"/>
      <path d="M0 22 V44 M-7 26 V41 M7 26 V41" stroke="#D9794C" stroke-width="3" stroke-linecap="round"/>
    </g>
  </g>
  <!-- 萤火与草 -->
  ${[[106, 784, 4], [320, 840, 3], [250, 902, 4.5], [616, 904, 4], [410, 776, 3.4], [72, 912, 3], [690, 786, 3]].map(([x, y, r]) => `<circle cx="${x}" cy="${y}" r="${r}" fill="#FFE39A" opacity="0.9"/><circle cx="${x}" cy="${y}" r="${r * 4.4}" fill="#FFE39A" opacity="0.16"/>`).join('')}
  <g fill="#0A1127">
    <path d="M0 960 Q16 900 28 868 Q34 914 36 960 Z"/><path d="M28 960 Q50 904 70 886 Q60 928 58 960 Z"/>
    <path d="M676 960 Q680 904 696 876 Q706 920 704 960 Z"/><path d="M446 960 Q458 918 476 900 Q470 938 468 960 Z"/>
  </g>
  `,
);

const files = Object.entries(posters);
const executablePath =
  process.env.CHROME_PATH ||
  [
    'C:/Program Files/Google/Chrome/Application/chrome.exe',
    'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  ].find((candidate) => fs.existsSync(candidate));

if (!executablePath) {
  throw new Error('No local Chrome or Edge executable was found for poster rendering.');
}

const browser = await chromium.launch({ executablePath, headless: true });
const page = await browser.newPage({ viewport: { width: 720, height: 960 }, deviceScaleFactor: 1 });
for (const [key, svg] of files) {
  fs.writeFileSync(path.join(svgDir, `${key}.svg`), svg, 'utf8');
  await page.setContent(
    `<!doctype html><html><head><style>html,body{margin:0;width:720px;height:960px;overflow:hidden;background:#000}svg{display:block}</style></head><body>${svg}</body></html>`,
  );
  await page.screenshot({ path: path.join(root, 'artwork', 'posters', `${key}.png`) });
  console.log(`rendered ${key}`);
}
await browser.close();
