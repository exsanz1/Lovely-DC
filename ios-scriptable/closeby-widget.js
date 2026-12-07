// Variables used by Scriptable.
// These must be at the very top of the file. Do not edit.
// icon-color: pink; icon-glyph: heart;

// ============================================================================
// CloseBy LDR — Widget iPhone (Scriptable)
// Salin blok konfigurasi di bawah ini dari Web PWA -> Pengaturan -> Setup Widget
// ============================================================================
const WORKER_BASE_URL = "https://ldr-widget-relay.lovely-dc.workers.dev";
const ROOM_ID = "ISI_ROOM_ID_DARI_PENGATURAN_PWA";
const WIDGET_SECRET = "ISI_WIDGET_SECRET_DARI_PENGATURAN_PWA";
const PWA_URL = "https://closeby-ldr.pages.dev";
const PARTNER_UID = ""; // Opsional (otomatis terisi saat Salin Konfigurasi di Web PWA)

// ============================================================================
// Warna Tema — Strawberry Milk & Scrapbook Stationery (Light & Dark otomatis)
// ============================================================================
const COLORS = {
  bg: Color.dynamic(new Color("#FFF8F5"), new Color("#191416")),
  surface: Color.dynamic(new Color("#F7ECEA"), new Color("#282024")),
  textPrimary: Color.dynamic(new Color("#2D2124"), new Color("#F7ECEE")),
  textSecondary: Color.dynamic(new Color("#6B575C"), new Color("#BBA9AD")),
  textMuted: Color.dynamic(new Color("#836E73"), new Color("#98868A")),
  accent: Color.dynamic(new Color("#C84B66"), new Color("#F08CA3")),
  accentSoft: Color.dynamic(new Color("#FCECEF"), new Color("#3A242B")),
  white: new Color("#FFFFFF"),
};

// ============================================================================
// Cache Lokal (FileManager.local) agar tetap tampil saat offline / sinyal lemah
// ============================================================================
const fm = FileManager.local();
const cacheDir = fm.joinPath(fm.cacheDirectory(), "closeby-ldr-widget");
if (!fm.fileExists(cacheDir)) {
  fm.createDirectory(cacheDir, true);
}
const FEED_CACHE_PATH = fm.joinPath(cacheDir, "feed.json");
const IMG_CACHE_PATH = fm.joinPath(cacheDir, "latest-moment.jpg");
const IMG_URL_CACHE_PATH = fm.joinPath(cacheDir, "latest-moment-url.txt");

function isConfigured() {
  return (
    Boolean(WORKER_BASE_URL) &&
    Boolean(ROOM_ID) &&
    !ROOM_ID.startsWith("ISI_") &&
    Boolean(WIDGET_SECRET) &&
    !WIDGET_SECRET.startsWith("ISI_")
  );
}

function readCachedFeed() {
  try {
    if (!fm.fileExists(FEED_CACHE_PATH)) return null;
    const raw = fm.readString(FEED_CACHE_PATH);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

function writeCachedFeed(feed) {
  try {
    fm.writeString(FEED_CACHE_PATH, JSON.stringify(feed));
  } catch {
    // Abaikan error tulis cache
  }
}

async function fetchFeedWithCache() {
  const baseUrl = WORKER_BASE_URL.replace(/\/+$/, "");
  const endpoint = `${baseUrl}/widget-feed?roomId=${encodeURIComponent(ROOM_ID)}`;

  try {
    const req = new Request(endpoint);
    req.method = "GET";
    req.timeoutInterval = 12;
    // Worker memvalidasi secret via header X-Widget-Secret (bukan query string)
    req.headers = {
      "X-Widget-Secret": WIDGET_SECRET,
      Accept: "application/json",
    };

    const data = await req.loadJSON();
    if (data && data.roomId) {
      writeCachedFeed(data);
      return { feed: data, fromCache: false, error: null };
    }

    const cached = readCachedFeed();
    return {
      feed: cached,
      fromCache: Boolean(cached),
      error: (data && data.error) || "Gagal memuat data ruang",
    };
  } catch (err) {
    const cached = readCachedFeed();
    return {
      feed: cached,
      fromCache: Boolean(cached),
      error: cached ? null : String(err),
    };
  }
}

async function loadImageWithCache(imageUrl) {
  if (!imageUrl || !imageUrl.startsWith("https://res.cloudinary.com/")) {
    return fm.fileExists(IMG_CACHE_PATH) ? fm.readImage(IMG_CACHE_PATH) : null;
  }

  try {
    if (fm.fileExists(IMG_URL_CACHE_PATH) && fm.fileExists(IMG_CACHE_PATH)) {
      const cachedUrl = fm.readString(IMG_URL_CACHE_PATH).trim();
      if (cachedUrl === imageUrl) {
        const cachedImg = fm.readImage(IMG_CACHE_PATH);
        if (cachedImg) return cachedImg;
      }
    }

    const req = new Request(imageUrl);
    req.timeoutInterval = 15;
    const img = await req.loadImage();
    if (img) {
      try {
        fm.writeImage(IMG_CACHE_PATH, img);
        fm.writeString(IMG_URL_CACHE_PATH, imageUrl);
      } catch {
        // Abaikan error tulis cache gambar
      }
      return img;
    }
  } catch {
    // Fallback ke gambar cache terakhir saat offline
  }

  return fm.fileExists(IMG_CACHE_PATH) ? fm.readImage(IMG_CACHE_PATH) : null;
}

// ============================================================================
// Helper Data & Format
// ============================================================================
function resolvePartnerInfo(feed) {
  const members = feed.members || {};
  const memberMoods = feed.memberMoods || {};
  const memberIds = Object.keys(members);

  let partnerUid = PARTNER_UID && members[PARTNER_UID] ? PARTNER_UID : "";

  if (!partnerUid && feed.latestMoment && feed.latestMoment.senderUid && members[feed.latestMoment.senderUid]) {
    partnerUid = feed.latestMoment.senderUid;
  }

  if (!partnerUid) {
    // Pilih anggota dengan update mood paling baru jika belum ada PARTNER_UID
    let newestTime = -1;
    for (const uid of memberIds) {
      const m = memberMoods[uid];
      const ts = m && m.updatedAt ? Date.parse(m.updatedAt) : 0;
      if (ts > newestTime) {
        newestTime = ts;
        partnerUid = uid;
      }
    }
  }

  if (!partnerUid && memberIds.length > 0) {
    partnerUid = memberIds[0];
  }

  const partnerName =
    (partnerUid && members[partnerUid] && members[partnerUid].displayName) || "Pasangan";
  const partnerMoodObj = partnerUid ? memberMoods[partnerUid] : null;
  const partnerMood = partnerMoodObj && partnerMoodObj.mood ? partnerMoodObj.mood : "";

  const latest = feed.latestMoment || null;
  const senderUid = latest ? latest.senderUid : "";
  const senderName =
    (senderUid && members[senderUid] && members[senderUid].displayName) || partnerName;

  return {
    partnerName,
    partnerMood,
    senderName,
    latest,
  };
}

function formatClock(isoString) {
  if (!isoString) return "";
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return "";
  const df = new DateFormatter();
  df.dateFormat = "HH:mm";
  return df.string(date);
}

function moodSfSymbolName(moodLabel) {
  const lower = (moodLabel || "").toLowerCase();
  if (lower.includes("kerja")) return "laptopcomputer";
  if (lower.includes("makan")) return "fork.knife";
  if (lower.includes("telepon") || lower.includes("call")) return "phone.fill";
  if (lower.includes("ngantuk") || lower.includes("tidur")) return "moon.fill";
  if (lower.includes("peluk")) return "sparkles";
  return "heart.fill";
}

function addMoodBadge(container, moodLabel, darkOverlay) {
  const pill = container.addStack();
  pill.layoutHorizontally();
  pill.centerAlignContent();
  pill.cornerRadius = 9;
  pill.setPadding(4, 8, 4, 8);
  pill.backgroundColor = darkOverlay ? new Color("#1E1518", 0.68) : COLORS.accentSoft;

  const sym = SFSymbol.named(moodSfSymbolName(moodLabel));
  sym.applyFont(Font.mediumSystemFont(10));
  const icon = pill.addImage(sym.image);
  icon.imageSize = new Size(11, 11);
  icon.tintColor = darkOverlay ? new Color("#F5A9BA") : COLORS.accent;

  pill.addSpacer(4);

  const label = pill.addText(moodLabel);
  label.font = Font.semiboldSystemFont(10.5);
  label.textColor = darkOverlay ? COLORS.white : COLORS.textPrimary;
  label.lineLimit = 1;
}

// ============================================================================
// Tampilan Widget — Setup / Error / Small (2x2) / Medium (4x2)
// ============================================================================
function buildNoticeWidget(title, subtitle) {
  const widget = new ListWidget();
  widget.backgroundColor = COLORS.bg;
  widget.setPadding(14, 14, 14, 14);
  if (PWA_URL && PWA_URL.startsWith("https://")) {
    widget.url = PWA_URL;
  }

  const sym = SFSymbol.named("heart.text.square");
  sym.applyFont(Font.regularSystemFont(22));
  const icon = widget.addImage(sym.image);
  icon.imageSize = new Size(24, 24);
  icon.tintColor = COLORS.accent;

  widget.addSpacer(8);

  const t = widget.addText(title);
  t.font = Font.semiboldSystemFont(14);
  t.textColor = COLORS.textPrimary;
  t.lineLimit = 2;

  widget.addSpacer(4);

  const s = widget.addText(subtitle);
  s.font = Font.regularSystemFont(11.5);
  s.textColor = COLORS.textSecondary;
  s.lineLimit = 3;

  return widget;
}

function buildSmallWidget(info, momentImage, fromCache) {
  const widget = new ListWidget();
  if (PWA_URL && PWA_URL.startsWith("https://")) {
    widget.url = PWA_URL;
  }
  widget.refreshAfterDate = new Date(Date.now() + 15 * 60 * 1000);

  if (!momentImage) {
    widget.backgroundColor = COLORS.bg;
    widget.setPadding(12, 12, 12, 12);

    if (info.partnerMood) {
      addMoodBadge(widget, info.partnerMood, false);
    }

    widget.addSpacer();

    const sym = SFSymbol.named("envelope.open.fill");
    sym.applyFont(Font.regularSystemFont(24));
    const icon = widget.addImage(sym.image);
    icon.imageSize = new Size(26, 26);
    icon.tintColor = COLORS.accent;

    widget.addSpacer(6);

    const nameText = widget.addText(info.partnerName);
    nameText.font = Font.semiboldSystemFont(14);
    nameText.textColor = COLORS.textPrimary;
    nameText.lineLimit = 1;

    const hint = widget.addText("Ketuk untuk kirim momen");
    hint.font = Font.regularSystemFont(11);
    hint.textColor = COLORS.textSecondary;
    hint.lineLimit = 1;

    return widget;
  }

  // Full-bleed photo/doodle + gradient gelap halus di bawah
  widget.backgroundImage = momentImage;
  const gradient = new LinearGradient();
  gradient.locations = [0.0, 0.48, 1.0];
  gradient.colors = [
    new Color("#140E10", 0.22),
    new Color("#140E10", 0.05),
    new Color("#140E10", 0.8),
  ];
  widget.backgroundGradient = gradient;
  widget.setPadding(10, 11, 10, 11);

  // Pojok atas: badge mood pasangan (atau nama pasangan jika mood belum diatur)
  const topRow = widget.addStack();
  topRow.layoutHorizontally();
  addMoodBadge(topRow, info.partnerMood || info.partnerName, true);
  topRow.addSpacer();

  widget.addSpacer();

  // Bawah: caption + jam update
  const captionStr =
    (info.latest && info.latest.caption) ||
    (info.latest && info.latest.type === "DOODLE" ? "Coretan tangan" : info.senderName);

  const captionText = widget.addText(captionStr);
  captionText.font = Font.semiboldSystemFont(12.5);
  captionText.textColor = COLORS.white;
  captionText.lineLimit = 2;
  captionText.shadowColor = new Color("#000000", 0.45);
  captionText.shadowRadius = 2;
  captionText.shadowOffset = new Point(0, 1);

  const clock = formatClock(info.latest && info.latest.createdAt);
  if (clock || fromCache) {
    widget.addSpacer(2);
    const metaParts = [info.senderName];
    if (clock) metaParts.push(clock);
    if (fromCache) metaParts.push("offline");

    const meta = widget.addText(metaParts.join(" · "));
    meta.font = Font.mediumSystemFont(10);
    meta.textColor = new Color("#FFFFFF", 0.82);
    meta.lineLimit = 1;
  }

  return widget;
}

function buildMediumWidget(info, momentImage, fromCache) {
  const widget = new ListWidget();
  widget.backgroundColor = COLORS.bg;
  widget.setPadding(12, 12, 12, 12);
  if (PWA_URL && PWA_URL.startsWith("https://")) {
    widget.url = PWA_URL;
  }
  widget.refreshAfterDate = new Date(Date.now() + 15 * 60 * 1000);

  const root = widget.addStack();
  root.layoutHorizontally();
  root.centerAlignContent();

  // Sisi kiri: Foto / doodle dengan sudut membulat
  const photoBox = root.addStack();
  photoBox.size = new Size(126, 126);
  photoBox.cornerRadius = 14;
  photoBox.backgroundColor = COLORS.surface;
  photoBox.centerAlignContent();

  if (momentImage) {
    const imgEl = photoBox.addImage(momentImage);
    imgEl.imageSize = new Size(126, 126);
    imgEl.cornerRadius = 14;
    imgEl.applyFillingContentMode();
  } else {
    const placeholder = SFSymbol.named("photo.on.rectangle.angled");
    placeholder.applyFont(Font.regularSystemFont(26));
    const icon = photoBox.addImage(placeholder.image);
    icon.imageSize = new Size(28, 28);
    icon.tintColor = COLORS.textMuted;
  }

  root.addSpacer(13);

  // Sisi kanan: Nama pasangan, badge mood, caption, jam update
  const right = root.addStack();
  right.layoutVertically();
  right.size = new Size(0, 126);

  const nameRow = right.addStack();
  nameRow.layoutHorizontally();
  nameRow.centerAlignContent();

  const nameEl = nameRow.addText(info.partnerName);
  nameEl.font = Font.semiboldSystemFont(16);
  nameEl.textColor = COLORS.textPrimary;
  nameEl.lineLimit = 1;

  right.addSpacer(5);

  if (info.partnerMood) {
    addMoodBadge(right, info.partnerMood, false);
    right.addSpacer(8);
  } else {
    const connected = right.addText("Ruang terhubung");
    connected.font = Font.regularSystemFont(11.5);
    connected.textColor = COLORS.textMuted;
    connected.lineLimit = 1;
    right.addSpacer(8);
  }

  const captionStr =
    (info.latest && info.latest.caption) ||
    (info.latest
      ? info.latest.type === "DOODLE"
        ? "Coretan tangan terbaru"
        : "Foto terbaru dari ruang kalian"
      : "Ketuk untuk kirim foto atau coretan");

  const captionEl = right.addText(captionStr);
  captionEl.font = Font.regularSystemFont(13);
  captionEl.textColor = COLORS.textSecondary;
  captionEl.lineLimit = 2;

  right.addSpacer();

  const clock = formatClock(info.latest && info.latest.createdAt);
  const footerParts = [];
  if (info.latest) footerParts.push(info.senderName);
  if (clock) footerParts.push(clock);
  if (fromCache) footerParts.push("cache");

  const footerText = footerParts.length > 0 ? footerParts.join(" · ") : "CloseBy LDR";
  const footerEl = right.addText(footerText);
  footerEl.font = Font.regularMonospacedSystemFont(10.5);
  footerEl.textColor = COLORS.textMuted;
  footerEl.lineLimit = 1;

  return widget;
}

// ============================================================================
// Entrypoint Scriptable
// ============================================================================
async function main() {
  if (!isConfigured()) {
    const w = buildNoticeWidget(
      "Setup CloseBy Widget",
      "Salin konfigurasi dari Web PWA -> Pengaturan, lalu tempel di bagian atas skrip ini.",
    );
    finish(w);
    return;
  }

  const { feed, fromCache, error } = await fetchFeedWithCache();
  if (!feed) {
    const w = buildNoticeWidget(
      "Belum dapat memuat ruang",
      error || "Periksa koneksi internet atau konfigurasi Room ID & Widget Secret.",
    );
    finish(w);
    return;
  }

  const info = resolvePartnerInfo(feed);
  const momentImage = info.latest ? await loadImageWithCache(info.latest.imageUrl) : null;

  const family = config.widgetFamily || "medium";
  const widget =
    family === "small"
      ? buildSmallWidget(info, momentImage, fromCache)
      : buildMediumWidget(info, momentImage, fromCache);

  finish(widget);
}

function finish(widget) {
  if (config.runsInWidget) {
    Script.setWidget(widget);
  } else {
    widget.presentMedium();
  }
  Script.complete();
}

await main();
