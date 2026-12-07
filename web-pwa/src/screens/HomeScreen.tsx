import { useEffect, useRef, useState, type ChangeEvent } from "react";
import { Camera, Heart, Image as ImageIcon, PenTool, Settings, X } from "lucide-react";
import {
  MOOD_PRESETS,
  type MomentHistoryItem,
  type RoomData,
  type UserProfile,
} from "../types";
import { compressImageFile } from "../lib/imageUtils";
import { sendMoment, sendPoke, updateMood } from "../lib/roomService";
import { CuteEmptyEnvelope, MoodIcon, TwoDotHeartMark } from "../components/Marks";

interface HomeScreenProps {
  uid: string;
  partnerProfile: UserProfile | null;
  room: RoomData;
  recentMoments: MomentHistoryItem[];
  onOpenDoodle: () => void;
  onOpenSettings: () => void;
  onToast: (msg: string) => void;
}

function formatClock(millis: number): string {
  if (!millis) return "";
  return new Intl.DateTimeFormat("id-ID", {
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  }).format(new Date(millis));
}

function formatDateClock(millis: number): string {
  if (!millis) return "";
  return new Intl.DateTimeFormat("id-ID", {
    day: "numeric",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  }).format(new Date(millis));
}

export function HomeScreen({
  uid,
  partnerProfile,
  room,
  recentMoments,
  onOpenDoodle,
  onOpenSettings,
  onToast,
}: HomeScreenProps) {
  const cameraInputRef = useRef<HTMLInputElement | null>(null);
  const galleryInputRef = useRef<HTMLInputElement | null>(null);
  const photoDialogRef = useRef<HTMLDialogElement | null>(null);
  const archiveDialogRef = useRef<HTMLDialogElement | null>(null);

  const [pendingFile, setPendingFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [caption, setCaption] = useState("");
  const [uploading, setUploading] = useState(false);
  const [sendingPoke, setSendingPoke] = useState(false);
  const [pokePop, setPokePop] = useState(false);
  const [updatingMood, setUpdatingMood] = useState<string | null>(null);
  const [selectedArchive, setSelectedArchive] = useState<MomentHistoryItem | null>(null);

  const partnerUid = room.memberUids.find((id) => id !== uid) ?? "";
  const partnerName = partnerProfile?.displayName || "Pasangan";
  const partnerMood = partnerUid ? room.memberMoods[partnerUid] : undefined;
  const myMood = room.memberMoods[uid];

  useEffect(() => {
    const dialog = photoDialogRef.current;
    if (!dialog) return;
    if (pendingFile && !dialog.open) {
      dialog.showModal();
    } else if (!pendingFile && dialog.open) {
      dialog.close();
    }
  }, [pendingFile]);

  useEffect(() => {
    const dialog = archiveDialogRef.current;
    if (!dialog) return;
    if (selectedArchive && !dialog.open) {
      dialog.showModal();
    } else if (!selectedArchive && dialog.open) {
      dialog.close();
    }
  }, [selectedArchive]);

  useEffect(() => {
    return () => {
      if (previewUrl) URL.revokeObjectURL(previewUrl);
    };
  }, [previewUrl]);

  function clearPendingPhoto() {
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    setPendingFile(null);
    setPreviewUrl(null);
    setCaption("");
    if (cameraInputRef.current) cameraInputRef.current.value = "";
    if (galleryInputRef.current) galleryInputRef.current.value = "";
  }

  function handleFilePicked(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!file.type.startsWith("image/")) {
      onToast("Pilih file foto atau gambar");
      return;
    }
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    setPendingFile(file);
    setPreviewUrl(URL.createObjectURL(file));
    setCaption("");
  }

  async function handleConfirmSendPhoto() {
    if (!pendingFile) return;
    const fileToUpload = pendingFile;
    const captionToSend = caption;
    clearPendingPhoto();

    setUploading(true);
    try {
      const compressed = await compressImageFile(fileToUpload, 800, 0.78);
      await sendMoment(uid, room.roomId, "PHOTO", compressed, captionToSend);
      onToast("Foto terkirim ke pasangan");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "Gagal mengirim foto");
    } finally {
      setUploading(false);
    }
  }

  async function handlePoke() {
    if (sendingPoke) return;
    setSendingPoke(true);
    setPokePop(true);
    window.setTimeout(() => setPokePop(false), 220);

    try {
      const delivered = await sendPoke(room.roomId);
      onToast(
        delivered
          ? `Detak jantung terkirim ke ${partnerName}`
          : "Tersimpan, menunggu notifikasi aktif di perangkat pasangan",
      );
    } catch (err) {
      onToast(err instanceof Error ? err.message : "Gagal mengirim detak jantung");
    } finally {
      setSendingPoke(false);
    }
  }

  async function handleMoodSelect(label: string) {
    if (updatingMood) return;
    setUpdatingMood(label);
    try {
      await updateMood(uid, room.roomId, label);
      onToast(`Mood diatur ke ${label}`);
    } catch (err) {
      onToast(err instanceof Error ? err.message : "Gagal memperbarui mood");
    } finally {
      setUpdatingMood(null);
    }
  }

  const latest = room.latestMoment;
  const latestSenderLabel = latest
    ? latest.senderUid === uid
      ? "Dari kamu"
      : partnerName
    : "";

  return (
    <>
      <header className="top-bar">
        <div className="top-bar-left">
          <div style={{ minWidth: 0 }}>
            <div className="row-inline" style={{ gap: 8 }}>
              <h1
                className="serif-header"
                style={{
                  overflow: "hidden",
                  textOverflow: "ellipsis",
                  whiteSpace: "nowrap",
                }}
              >
                {partnerName}
              </h1>
              <TwoDotHeartMark paired width={30} />
            </div>
            <div className="row-inline" style={{ gap: 6, marginTop: 2 }}>
              {partnerMood ? (
                <>
                  <span style={{ color: "var(--accent)", display: "inline-flex" }}>
                    <MoodIcon label={partnerMood.mood} size={13} />
                  </span>
                  <span className="text-secondary">{partnerMood.mood}</span>
                  {partnerMood.updatedAtMillis > 0 && (
                    <span className="mono-meta">
                      {formatClock(partnerMood.updatedAtMillis)}
                    </span>
                  )}
                </>
              ) : (
                <span className="text-secondary text-muted">Ruang terhubung</span>
              )}
            </div>
          </div>
        </div>

        <button
          type="button"
          className="icon-btn"
          aria-label="Pengaturan"
          onClick={onOpenSettings}
        >
          <Settings size={19} strokeWidth={1.6} />
        </button>
      </header>

      <main className="page-content fade-enter">
        {/* Hidden native camera & photo library pickers */}
        <input
          ref={cameraInputRef}
          type="file"
          accept="image/*"
          capture="environment"
          hidden
          onChange={handleFilePicked}
        />
        <input
          ref={galleryInputRef}
          type="file"
          accept="image/*"
          hidden
          onChange={handleFilePicked}
        />

        {/* Polaroid Hero Frame with Washi Tape */}
        <section className="polaroid-wrap" aria-label="Momen terbaru">
          <div className="washi-tape" aria-hidden="true" />
          <div className="polaroid-card">
            <div className="polaroid-photo-box">
              {latest ? (
                <img
                  src={latest.imageUrl}
                  alt={latest.caption || "Momen terakhir pasangan"}
                />
              ) : (
                <div className="polaroid-empty">
                  <CuteEmptyEnvelope />
                  <p className="section-title">Belum ada foto atau coretan</p>
                  <p className="text-secondary">
                    Kirim momen pertamamu untuk tampil di layar utama kalian
                  </p>
                </div>
              )}

              {uploading && (
                <div className="polaroid-overlay">
                  <span className="spinner" />
                  <span>Mengirim momen...</span>
                </div>
              )}
            </div>

            {latest && (
              <div className="polaroid-footer">
                <div style={{ minWidth: 0 }}>
                  <p className="polaroid-caption">
                    {latest.caption ||
                      (latest.type === "DOODLE" ? "Coretan tangan" : "Foto terbaru")}
                  </p>
                  <p className="text-secondary">{latestSenderLabel}</p>
                </div>
                {latest.createdAtMillis > 0 && (
                  <span className="mono-meta" style={{ flexShrink: 0 }}>
                    {formatClock(latest.createdAtMillis)}
                  </span>
                )}
              </div>
            )}
          </div>
        </section>

        {/* Capture Action Strip */}
        <section className="capture-row" aria-label="Kirim momen">
          <button
            type="button"
            className="btn btn--primary"
            disabled={uploading}
            onClick={() => cameraInputRef.current?.click()}
          >
            <Camera size={16} strokeWidth={1.6} />
            Kamera
          </button>
          <button
            type="button"
            className="btn btn--secondary"
            disabled={uploading}
            onClick={() => galleryInputRef.current?.click()}
          >
            <ImageIcon size={16} strokeWidth={1.6} />
            Galeri
          </button>
          <button
            type="button"
            className="btn btn--secondary"
            disabled={uploading}
            onClick={onOpenDoodle}
          >
            <PenTool size={16} strokeWidth={1.6} />
            Coretan
          </button>
        </section>

        {/* Heartbeat / Poke Card */}
        <section className="heartbeat-card" aria-label="Kirim detak jantung">
          <div className={`heartbeat-badge ${pokePop ? "heartbeat-badge--pop" : ""}`}>
            <Heart size={18} strokeWidth={1.6} fill="currentColor" />
          </div>
          <div style={{ flex: 1, minWidth: 0 }}>
            <p className="section-title" style={{ fontSize: 14 }}>
              Detak jantung
            </p>
            <p className="text-secondary" style={{ fontSize: 12 }}>
              Beri tahu {partnerName} kamu memikirkannya
            </p>
          </div>
          <button
            type="button"
            className="btn btn--primary btn--sm"
            disabled={sendingPoke}
            onClick={handlePoke}
          >
            {sendingPoke ? <span className="spinner" /> : "Kirim"}
          </button>
        </section>

        {/* Quick Mood Bar */}
        <section className="stack-sm" aria-label="Mood kamu">
          <div className="row-between">
            <h2 className="section-title">Mood kamu</h2>
            {myMood && myMood.updatedAtMillis > 0 && (
              <span className="mono-meta">
                {myMood.mood} · {formatClock(myMood.updatedAtMillis)}
              </span>
            )}
          </div>
          <div className="scroll-row">
            {MOOD_PRESETS.map((preset) => {
              const active = myMood?.mood === preset.label;
              const busy = updatingMood === preset.label;
              return (
                <button
                  key={preset.label}
                  type="button"
                  className={`mood-chip ${active ? "mood-chip--active" : ""}`}
                  disabled={updatingMood !== null}
                  onClick={() => handleMoodSelect(preset.label)}
                >
                  <MoodIcon label={preset.label} size={15} />
                  <span>{busy ? "..." : preset.label}</span>
                </button>
              );
            })}
          </div>
        </section>

        {/* Mini Polaroid Archive Strip */}
        {recentMoments.length > 0 && (
          <section className="stack-sm" aria-label="Arsip momen">
            <div className="row-between">
              <h2 className="section-title">Arsip</h2>
              <span className="mono-meta">{recentMoments.length}</span>
            </div>
            <div className="scroll-row" style={{ padding: "6px 2px" }}>
              {recentMoments.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  className="mini-print"
                  onClick={() => setSelectedArchive(item)}
                  aria-label={item.caption || "Lihat momen arsip"}
                >
                  <img src={item.imageUrl} alt={item.caption || "Arsip momen"} loading="lazy" />
                  <span className="mono-meta" style={{ fontSize: 10, textAlign: "center" }}>
                    {formatClock(item.createdAtMillis)}
                  </span>
                </button>
              ))}
            </div>
          </section>
        )}
      </main>

      {/* Photo Preview & Caption Dialog */}
      <dialog
        ref={photoDialogRef}
        className="ldr-dialog"
        onCancel={(e) => {
          e.preventDefault();
          clearPendingPhoto();
        }}
      >
        <div className="stack-lg">
          <div className="row-between">
            <h2 className="section-title">Kirim foto</h2>
            <button
              type="button"
              className="icon-btn"
              aria-label="Tutup"
              onClick={clearPendingPhoto}
            >
              <X size={18} strokeWidth={1.6} />
            </button>
          </div>

          {previewUrl && (
            <div className="polaroid-photo-box" style={{ aspectRatio: "1 / 1" }}>
              <img src={previewUrl} alt="Pratinjau foto" />
            </div>
          )}

          <label className="field">
            <span className="field-label">Catatan singkat (opsional)</span>
            <input
              className="field-input"
              type="text"
              maxLength={40}
              placeholder="Lagi minum kopi pagi..."
              value={caption}
              onChange={(e) => setCaption(e.target.value.slice(0, 40))}
            />
            <div className="field-helper">
              <span className="mono-meta">{caption.length}/40</span>
            </div>
          </label>

          <div className="btn-pair">
            <button type="button" className="btn btn--secondary" onClick={clearPendingPhoto}>
              Batal
            </button>
            <button
              type="button"
              className="btn btn--primary"
              onClick={handleConfirmSendPhoto}
            >
              Kirim foto
            </button>
          </div>
        </div>
      </dialog>

      {/* Archive Detail Dialog */}
      <dialog
        ref={archiveDialogRef}
        className="ldr-dialog"
        onCancel={(e) => {
          e.preventDefault();
          setSelectedArchive(null);
        }}
      >
        {selectedArchive && (
          <div className="stack-md">
            <div className="row-between">
              <span className="mono-meta">
                {selectedArchive.senderUid === uid ? "Dari kamu" : partnerName} ·{" "}
                {formatDateClock(selectedArchive.createdAtMillis)}
              </span>
              <button
                type="button"
                className="icon-btn"
                aria-label="Tutup"
                onClick={() => setSelectedArchive(null)}
              >
                <X size={18} strokeWidth={1.6} />
              </button>
            </div>
            <div className="polaroid-photo-box" style={{ aspectRatio: "1 / 1" }}>
              <img
                src={selectedArchive.imageUrl}
                alt={selectedArchive.caption || "Detail arsip"}
              />
            </div>
            {selectedArchive.caption && (
              <p className="polaroid-caption" style={{ WebkitLineClamp: 4 }}>
                {selectedArchive.caption}
              </p>
            )}
          </div>
        )}
      </dialog>
    </>
  );
}
