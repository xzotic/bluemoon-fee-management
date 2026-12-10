import React from "react";
import { MoonMark } from "./Layout";

// Three towers at night with lit windows: fills the middle of the side panel. Drawn here (no image file),
// with a fixed pattern of lit windows so it looks the same on every visit.
const TOWERS = [
  { x: 34, y: 92, w: 72, cols: 4 },
  { x: 122, y: 34, w: 96, cols: 5, crown: true },
  { x: 234, y: 108, w: 72, cols: 4 },
];
const GROUND = 232;
const STARS = [[28, 22, 1.2], [70, 48, 0.9], [96, 14, 1.4], [168, 10, 1], [246, 30, 1.3], [292, 58, 1], [318, 18, 1.4], [212, 70, 0.8], [52, 76, 0.8], [300, 92, 0.9]];

function SkylineArt() {
  const windows = [];
  TOWERS.forEach((t, ti) => {
    const gap = (t.w - 12) / t.cols;
    for (let row = 0; t.y + 16 + row * 14 < GROUND - 12; row++) {
      for (let col = 0; col < t.cols; col++) {
        const lit = (row * 7 + col * 13 + ti * 5) % 9 < 3;
        windows.push(
          <rect key={`${ti}-${row}-${col}`} x={t.x + 6 + col * gap + (gap - 9) / 2} y={t.y + 16 + row * 14}
            width="9" height="6" rx="1" className={lit ? "win lit" : "win"} />
        );
      }
    }
  });
  return (
    <svg className="auth-art" viewBox="0 0 340 240" role="img" aria-label="Tòa nhà BlueMoon về đêm">
      <defs>
        <linearGradient id="towerFill" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#1b2f5c" />
          <stop offset="1" stopColor="#12224a" />
        </linearGradient>
        <radialGradient id="groundGlow" cx="0.5" cy="1" r="0.6">
          <stop offset="0" stopColor="#f2d48a" stopOpacity=".18" />
          <stop offset="1" stopColor="#f2d48a" stopOpacity="0" />
        </radialGradient>
      </defs>
      {STARS.map(([x, y, r], i) => (
        <circle key={i} cx={x} cy={y} r={r} className="star" style={{ animationDelay: `${(i % 5) * 0.7}s` }} />
      ))}
      <rect x="0" y="150" width="340" height="90" fill="url(#groundGlow)" />
      {TOWERS.map((t, i) => (
        <g key={i}>
          {t.crown && <path d={`M${t.x + 14} ${t.y} L${t.x + t.w / 2} ${t.y - 16} L${t.x + t.w - 14} ${t.y} Z`} fill="#1b2f5c" />}
          {t.crown && <line x1={t.x + t.w / 2} y1={t.y - 16} x2={t.x + t.w / 2} y2={t.y - 30} stroke="#2c4683" strokeWidth="2" />}
          {t.crown && <circle cx={t.x + t.w / 2} cy={t.y - 31} r="2" className="beacon" />}
          <rect x={t.x} y={t.y} width={t.w} height={GROUND - t.y} rx="3" fill="url(#towerFill)" stroke="#2a4275" />
        </g>
      ))}
      {windows}
      <line x1="10" y1={GROUND} x2="330" y2={GROUND} stroke="#2a4275" strokeWidth="2" strokeLinecap="round" />
    </svg>
  );
}

// Glowing crescent moon with a few sparkles, for the top-right corner of the side panel.
const SPARKLES = [[22, 30, 5], [118, 24, 4], [128, 92, 6], [30, 112, 3.5]];

function MoonGlow() {
  return (
    <svg className="auth-sky" viewBox="0 0 150 140" aria-hidden="true">
      <defs>
        <radialGradient id="moonHalo" cx="0.5" cy="0.5" r="0.5">
          <stop offset="0" stopColor="#f2d48a" stopOpacity=".35" />
          <stop offset=".55" stopColor="#f2d48a" stopOpacity=".08" />
          <stop offset="1" stopColor="#f2d48a" stopOpacity="0" />
        </radialGradient>
      </defs>
      <circle cx="78" cy="68" r="64" fill="url(#moonHalo)" />
      {/* same crescent as the logo (24x24 path), scaled up */}
      <path transform="translate(48 38) scale(2.6)" d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z" className="moon" />
      {SPARKLES.map(([x, y, s], i) => (
        <path key={i} className="sparkle" style={{ animationDelay: `${i * 0.9}s` }}
          d={`M${x} ${y - s} Q${x} ${y} ${x + s} ${y} Q${x} ${y} ${x} ${y + s} Q${x} ${y} ${x - s} ${y} Q${x} ${y} ${x} ${y - s} Z`} />
      ))}
    </svg>
  );
}

// Shared frame for the sign-in and register pages: night panel on the left, form on the right.
export default function AuthShell({ children }) {
  return (
    <div className="auth">
      <section className="auth-side">
        <MoonGlow />
        <div className="brand">
          <span className="brand-mark"><MoonMark size={20} /></span>
          <div>
            <div className="brand-name">BlueMoon</div>
            <div className="brand-sub">Ban quản lý chung cư</div>
          </div>
        </div>
        <SkylineArt />
        <div className="auth-pitch">
          <h1>Khoản thu của từng hộ, rõ ràng mỗi tháng.</h1>
          <p>Quản lý cư dân, tạo khoản thu, ghi nhận thanh toán và xem thống kê tại một nơi.</p>
        </div>
        <svg className="auth-moon" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
          <path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z" />
        </svg>
      </section>
      <main className="auth-main">
        <div className="auth-card">{children}</div>
      </main>
    </div>
  );
}
