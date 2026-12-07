import { useEffect, useState } from "react";
import { Copy, Link2, LogOut, RefreshCw, Share2 } from "lucide-react";
import { createOrReuseInviteCode, joinWithInviteCode } from "../lib/roomService";
import { TwoDotHeartMark } from "../components/Marks";

interface PairingScreenProps {
  uid: string;
  existingInviteCode: string | null;
  partnerLeftNotice: string | null;
  onSignOut: () => void;
  onToast: (msg: string) => void;
}

export function PairingScreen({
  uid,
  existingInviteCode,
  partnerLeftNotice,
  onSignOut,
  onToast,
}: PairingScreenProps) {
  const [tab, setTab] = useState<"create" | "join">("create");
  const [inviteCode, setInviteCode] = useState<string | null>(existingInviteCode);
  const [inputCode, setInputCode] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (existingInviteCode) {
      setInviteCode(existingInviteCode);
    }
  }, [existingInviteCode]);

  useEffect(() => {
    if (partnerLeftNotice) {
      onToast(partnerLeftNotice);
    }
  }, [partnerLeftNotice, onToast]);

  async function handleGenerateCode() {
    setLoading(true);
    setError(null);
    try {
      const info = await createOrReuseInviteCode(uid);
      setInviteCode(info.code);
      onToast("Kode ruang berlaku 24 jam");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Gagal membuat kode ruang");
    } finally {
      setLoading(false);
    }
  }

  async function handleJoin() {
    if (inputCode.length !== 6) {
      setError("Masukkan 6 karakter kode dari pasangan");
      return;
    }
    setLoading(true);
    setError(null);
    try {
      await joinWithInviteCode(uid, inputCode);
      onToast("Terhubung dengan pasangan");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Kode tidak valid atau sudah kedaluwarsa");
    } finally {
      setLoading(false);
    }
  }

  async function handleCopy(code: string) {
    try {
      await navigator.clipboard.writeText(code);
      onToast(`Kode ${code} disalin`);
    } catch {
      onToast("Salin manual kode di layar");
    }
  }

  async function handleShare(code: string) {
    const text = `Gabung ke ruang CloseBy kita dengan kode: ${code}`;
    if (navigator.share) {
      try {
        await navigator.share({ title: "Kode CloseBy", text });
        return;
      } catch {
        // User canceled share sheet
        return;
      }
    }
    await handleCopy(code);
  }

  return (
    <>
      <header className="top-bar">
        <div className="top-bar-left">
          <TwoDotHeartMark paired={false} width={34} />
          <h1 className="serif-header">Hubungkan ruang</h1>
        </div>
        <button
          type="button"
          className="icon-btn"
          aria-label="Keluar"
          onClick={onSignOut}
        >
          <LogOut size={18} strokeWidth={1.6} />
        </button>
      </header>

      <main className="page-content fade-enter">
        <p className="text-body">Satu ruang privat hanya untuk dua perangkat</p>

        <div className="segmented" role="tablist">
          <button
            type="button"
            role="tab"
            aria-selected={tab === "create"}
            className={`segmented-item ${tab === "create" ? "segmented-item--active" : ""}`}
            onClick={() => {
              setTab("create");
              setError(null);
            }}
          >
            Buat kode
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === "join"}
            className={`segmented-item ${tab === "join" ? "segmented-item--active" : ""}`}
            onClick={() => {
              setTab("join");
              setError(null);
            }}
          >
            Masukkan kode
          </button>
        </div>

        {tab === "create" ? (
          <section className="panel">
            {inviteCode ? (
              <>
                <div className="row-between">
                  <h2 className="section-title">Tiket ruang</h2>
                  <span className="mono-meta">Berlaku 24 jam</span>
                </div>

                <hr className="dashed-divider" />

                <div className="ticket-code-box">
                  {inviteCode.slice(0, 3)} {inviteCode.slice(3)}
                </div>

                <p className="text-secondary">
                  Menunggu pasangan memasukkan kode ini di HP Android atau iPhone
                </p>

                <div className="btn-pair">
                  <button
                    type="button"
                    className="btn btn--secondary"
                    onClick={() => handleCopy(inviteCode)}
                  >
                    <Copy size={16} strokeWidth={1.6} />
                    Salin
                  </button>
                  <button
                    type="button"
                    className="btn btn--primary"
                    onClick={() => handleShare(inviteCode)}
                  >
                    <Share2 size={16} strokeWidth={1.6} />
                    Bagikan
                  </button>
                </div>

                <button
                  type="button"
                  className="btn btn--ghost"
                  disabled={loading}
                  onClick={handleGenerateCode}
                  style={{ alignSelf: "center" }}
                >
                  <RefreshCw size={15} strokeWidth={1.6} />
                  Buat kode baru
                </button>
              </>
            ) : (
              <>
                <p className="text-body">
                  Buat kode 6 karakter lalu kirim ke pasangan untuk menyambungkan ruang kalian
                </p>
                <button
                  type="button"
                  className="btn btn--primary btn--full"
                  disabled={loading}
                  onClick={handleGenerateCode}
                >
                  {loading ? <span className="spinner" /> : "Buat kode ruang"}
                </button>
              </>
            )}

            {error && <p className="text-error">{error}</p>}
          </section>
        ) : (
          <section className="panel">
            <p className="text-body">Masukkan 6 karakter kode dari pasangan</p>
            <label className="field">
              <span className="field-label">Kode ruang</span>
              <input
                className="field-input field-input--code"
                type="text"
                maxLength={6}
                placeholder="A7K9P2"
                value={inputCode}
                onChange={(e) => {
                  const cleaned = e.target.value
                    .toUpperCase()
                    .replace(/[^A-Z0-9]/g, "")
                    .slice(0, 6);
                  setInputCode(cleaned);
                  setError(null);
                }}
                disabled={loading}
              />
            </label>

            {error && <p className="text-error">{error}</p>}

            <button
              type="button"
              className="btn btn--primary btn--full"
              disabled={loading || inputCode.length !== 6}
              onClick={handleJoin}
            >
              {loading ? (
                <span className="spinner" />
              ) : (
                <>
                  <Link2 size={17} strokeWidth={1.6} />
                  Hubungkan
                </>
              )}
            </button>
          </section>
        )}
      </main>
    </>
  );
}
