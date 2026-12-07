import { useEffect, useRef, useState, type FormEvent } from "react";
import type { User } from "firebase/auth";
import {
  ArrowLeft,
  Bell,
  BellOff,
  Check,
  Copy,
  Eye,
  EyeOff,
  LogOut,
  Share,
  Smartphone,
  Unlink,
} from "lucide-react";
import type { RoomData, UserProfile } from "../types";
import {
  getExistingPushSubscription,
  isIosDevice,
  isStandalonePwa,
  subscribeToWebPush,
  unsubscribeFromWebPush,
} from "../lib/push";
import {
  saveWebPushSubscription,
  unpairRoom,
  updateUserDisplayName,
} from "../lib/roomService";
import { getWorkerBaseUrl } from "../lib/workerApi";

interface SettingsScreenProps {
  user: User;
  myProfile: UserProfile | null;
  partnerProfile: UserProfile | null;
  room: RoomData;
  onBack: () => void;
  onUnpaired: () => void;
  onSignOut: () => void;
  onToast: (msg: string) => void;
}

export function SettingsScreen({
  user,
  myProfile,
  partnerProfile,
  room,
  onBack,
  onUnpaired,
  onSignOut,
  onToast,
}: SettingsScreenProps) {
  const unpairDialogRef = useRef<HTMLDialogElement | null>(null);

  const [displayName, setDisplayName] = useState(
    myProfile?.displayName || user.displayName || "",
  );
  const [savingName, setSavingName] = useState(false);

  const [pushBusy, setPushBusy] = useState(false);
  const [browserSubActive, setBrowserSubActive] = useState(false);
  const [pushError, setPushError] = useState<string | null>(null);

  const [showSecret, setShowSecret] = useState(false);
  const [copiedConfig, setCopiedConfig] = useState(false);
  const [unpairing, setUnpairing] = useState(false);

  const ios = isIosDevice();
  const standalone = isStandalonePwa();
  const needsHomeScreenInstall = ios && !standalone;

  const isPushConnected = Boolean(myProfile?.webPushSubscription) && browserSubActive;
  const partnerName = partnerProfile?.displayName || "Pasangan";
  const workerBaseUrl =
    getWorkerBaseUrl() || "https://ldr-widget-relay.lovely-dc.workers.dev";
  const pwaUrl = typeof window !== "undefined" ? window.location.origin : "";

  useEffect(() => {
    if (myProfile?.displayName) {
      setDisplayName(myProfile.displayName);
    }
  }, [myProfile?.displayName]);

  useEffect(() => {
    let mounted = true;
    getExistingPushSubscription().then((sub) => {
      if (mounted) setBrowserSubActive(Boolean(sub));
    });
    return () => {
      mounted = false;
    };
  }, []);

  async function handleSaveName(e: FormEvent) {
    e.preventDefault();
    const clean = displayName.trim();
    if (!clean) {
      onToast("Nama panggilan tidak boleh kosong");
      return;
    }
    setSavingName(true);
    try {
      await updateUserDisplayName(user, clean);
      onToast("Nama panggilan disimpan");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "Gagal menyimpan nama");
    } finally {
      setSavingName(false);
    }
  }

  // Triggered directly from user click gesture (required by Safari iOS 16.4+)
  async function handleEnablePush() {
    setPushBusy(true);
    setPushError(null);
    try {
      const subscription = await subscribeToWebPush();
      await saveWebPushSubscription(user.uid, subscription);
      setBrowserSubActive(true);
      onToast("Notifikasi push aktif di perangkat ini");
    } catch (err) {
      const msg = err instanceof Error ? err.message : "Gagal mengaktifkan notifikasi";
      setPushError(msg);
      onToast(msg);
    } finally {
      setPushBusy(false);
    }
  }

  async function handleDisablePush() {
    setPushBusy(true);
    setPushError(null);
    try {
      await unsubscribeFromWebPush();
      await saveWebPushSubscription(user.uid, null);
      setBrowserSubActive(false);
      onToast("Notifikasi push dinonaktifkan");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "Gagal menonaktifkan notifikasi");
    } finally {
      setPushBusy(false);
    }
  }

  async function copyText(text: string, message: string) {
    try {
      await navigator.clipboard.writeText(text);
      onToast(message);
      return true;
    } catch {
      onToast("Gagal menyalin otomatis, salin manual dari kotak");
      return false;
    }
  }

  async function handleCopyScriptableConfig() {
    const partnerUid = room.memberUids.find((id) => id !== user.uid) ?? "";
    const snippet = [
      `const WORKER_BASE_URL = "${workerBaseUrl}";`,
      `const ROOM_ID = "${room.roomId}";`,
      `const WIDGET_SECRET = "${room.widgetSecret}";`,
      `const PWA_URL = "${pwaUrl}";`,
      `const PARTNER_UID = "${partnerUid}";`,
    ].join("\n");

    const ok = await copyText(snippet, "Konfigurasi Scriptable disalin");
    if (ok) {
      setCopiedConfig(true);
      window.setTimeout(() => setCopiedConfig(false), 2200);
    }
  }

  async function handleConfirmUnpair() {
    setUnpairing(true);
    try {
      await unpairRoom(user.uid, room.roomId);
      unpairDialogRef.current?.close();
      onToast("Koneksi ruang diputus");
      onUnpaired();
    } catch (err) {
      onToast(err instanceof Error ? err.message : "Gagal memutuskan koneksi");
    } finally {
      setUnpairing(false);
    }
  }

  const maskedSecret =
    room.widgetSecret.length > 8
      ? `${room.widgetSecret.slice(0, 4)}••••••••••••${room.widgetSecret.slice(-4)}`
      : "••••••••";

  return (
    <>
      <header className="top-bar">
        <div className="top-bar-left">
          <button
            type="button"
            className="icon-btn"
            aria-label="Kembali"
            onClick={onBack}
          >
            <ArrowLeft size={20} strokeWidth={1.6} />
          </button>
          <h1 className="serif-header">Pengaturan</h1>
        </div>
      </header>

      <main className="page-content fade-enter">
        {/* Profile */}
        <section className="panel">
          <div className="row-between">
            <h2 className="section-title">Profil</h2>
            <span className="text-secondary">Pasangan: {partnerName}</span>
          </div>

          <form className="stack-md" onSubmit={handleSaveName}>
            <label className="field">
              <span className="field-label">Nama panggilan</span>
              <input
                className="field-input"
                type="text"
                maxLength={50}
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                disabled={savingName}
              />
            </label>
            <button
              type="submit"
              className="btn btn--secondary btn--md"
              disabled={savingName || !displayName.trim()}
              style={{ alignSelf: "flex-start" }}
            >
              {savingName ? <span className="spinner" /> : "Simpan nama"}
            </button>
          </form>
        </section>

        {/* iOS Web Push Notification */}
        <section className="panel">
          <div className="row-between">
            <h2 className="section-title">Notifikasi Push</h2>
            <div className="row-inline" style={{ gap: 6 }}>
              <span
                className="status-dot"
                style={{
                  backgroundColor: isPushConnected
                    ? "var(--positive)"
                    : "var(--text-muted)",
                }}
              />
              <span className="mono-meta">
                {isPushConnected ? "Aktif" : "Belum aktif"}
              </span>
            </div>
          </div>

          <p className="text-body">
            Terima notifikasi saat {partnerName} mengirim foto, coretan, mood, atau detak
            jantung
          </p>

          {needsHomeScreenInstall && (
            <div
              className="panel panel--compact"
              style={{
                backgroundColor: "var(--peach-soft)",
                borderColor: "var(--hairline-strong)",
                gap: "var(--space-2)",
              }}
            >
              <div className="row-inline">
                <Share size={15} strokeWidth={1.6} style={{ color: "var(--accent)" }} />
                <span className="section-title" style={{ fontSize: 13 }}>
                  Tambahkan ke Home Screen iPhone dulu
                </span>
              </div>
              <p className="text-secondary">
                iOS Safari mewajibkan aplikasi dibuka dari Home Screen agar notifikasi push
                berjalan. Ketuk tombol Share di bawah Safari, pilih Add to Home Screen, lalu
                buka ikon CloseBy.
              </p>
            </div>
          )}

          {pushError && <p className="text-error">{pushError}</p>}

          {isPushConnected ? (
            <button
              type="button"
              className="btn btn--secondary btn--full"
              disabled={pushBusy}
              onClick={handleDisablePush}
            >
              {pushBusy ? (
                <span className="spinner" />
              ) : (
                <>
                  <BellOff size={16} strokeWidth={1.6} />
                  Nonaktifkan Notifikasi Push
                </>
              )}
            </button>
          ) : (
            <button
              type="button"
              className="btn btn--primary btn--full"
              disabled={pushBusy}
              onClick={handleEnablePush}
            >
              {pushBusy ? (
                <span className="spinner" />
              ) : (
                <>
                  <Bell size={16} strokeWidth={1.6} />
                  Aktifkan Notifikasi Push
                </>
              )}
            </button>
          )}
        </section>

        {/* iPhone Scriptable Widget Setup */}
        <section className="panel">
          <div className="row-inline">
            <Smartphone size={17} strokeWidth={1.6} style={{ color: "var(--accent)" }} />
            <h2 className="section-title">Setup Widget iPhone (Scriptable)</h2>
          </div>

          <p className="text-body">
            Salin konfigurasi di bawah lalu tempel ke bagian atas skrip{" "}
            <span className="mono-meta">closeby-widget.js</span> di aplikasi Scriptable
          </p>

          <div className="stack-sm">
            <span className="field-label">Room ID</span>
            <div className="code-row">
              <span className="code-row-text">{room.roomId}</span>
              <button
                type="button"
                className="icon-btn"
                aria-label="Salin Room ID"
                onClick={() => copyText(room.roomId, "Room ID disalin")}
              >
                <Copy size={15} strokeWidth={1.6} />
              </button>
            </div>
          </div>

          <div className="stack-sm">
            <span className="field-label">Widget Secret</span>
            <div className="code-row">
              <span className="code-row-text">
                {showSecret ? room.widgetSecret : maskedSecret}
              </span>
              <button
                type="button"
                className="icon-btn"
                aria-label={showSecret ? "Sembunyikan secret" : "Tampilkan secret"}
                onClick={() => setShowSecret((v) => !v)}
              >
                {showSecret ? (
                  <EyeOff size={15} strokeWidth={1.6} />
                ) : (
                  <Eye size={15} strokeWidth={1.6} />
                )}
              </button>
              <button
                type="button"
                className="icon-btn"
                aria-label="Salin Widget Secret"
                onClick={() => copyText(room.widgetSecret, "Widget Secret disalin")}
              >
                <Copy size={15} strokeWidth={1.6} />
              </button>
            </div>
          </div>

          <button
            type="button"
            className="btn btn--primary btn--full"
            onClick={handleCopyScriptableConfig}
          >
            {copiedConfig ? (
              <>
                <Check size={16} strokeWidth={1.8} />
                Konfigurasi tersalin
              </>
            ) : (
              <>
                <Copy size={16} strokeWidth={1.6} />
                Salin konfigurasi Scriptable
              </>
            )}
          </button>

          <p className="text-secondary">
            Jangan bagikan Widget Secret ke orang lain. Skrip mengirimkan secret melalui
            header <span className="mono-meta">X-Widget-Secret</span>.
          </p>
        </section>

        {/* Room & Account */}
        <section className="panel">
          <h2 className="section-title">Ruang dan akun</h2>

          <button
            type="button"
            className="btn btn--danger btn--full"
            onClick={() => unpairDialogRef.current?.showModal()}
          >
            <Unlink size={16} strokeWidth={1.6} />
            Putuskan koneksi pasangan
          </button>

          <button
            type="button"
            className="btn btn--secondary btn--full"
            onClick={onSignOut}
          >
            <LogOut size={16} strokeWidth={1.6} />
            Keluar dari akun
          </button>
        </section>
      </main>

      {/* Unpair Confirmation Dialog */}
      <dialog ref={unpairDialogRef} className="ldr-dialog">
        <div className="stack-lg">
          <div className="stack-sm">
            <h2 className="section-title">Putuskan koneksi ruang</h2>
            <p className="text-body">
              Kamu akan keluar dari ruang bersama {partnerName}. Widget di layar utama akan
              berhenti memperbarui sampai kalian terhubung kembali dengan kode baru.
            </p>
          </div>
          <div className="btn-pair">
            <button
              type="button"
              className="btn btn--secondary"
              disabled={unpairing}
              onClick={() => unpairDialogRef.current?.close()}
            >
              Batal
            </button>
            <button
              type="button"
              className="btn btn--danger-solid"
              disabled={unpairing}
              onClick={handleConfirmUnpair}
            >
              {unpairing ? <span className="spinner" /> : "Putuskan"}
            </button>
          </div>
        </div>
      </dialog>
    </>
  );
}
