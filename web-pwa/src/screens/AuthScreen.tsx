import { useState, type FormEvent } from "react";
import {
  createUserWithEmailAndPassword,
  signInWithEmailAndPassword,
  signInWithPopup,
  signInWithRedirect,
  updateProfile,
} from "firebase/auth";
import { auth, googleProvider } from "../lib/firebase";
import { ensureUserProfile } from "../lib/roomService";
import { isStandalonePwa } from "../lib/push";
import { TwoDotHeartMark } from "../components/Marks";

export function AuthScreen() {
  const [isRegister, setIsRegister] = useState(false);
  const [displayName, setDisplayName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleEmailSubmit(e: FormEvent) {
    e.preventDefault();
    if (!auth) {
      setError("Firebase Web belum dikonfigurasi di file .env");
      return;
    }
    if (!email.trim() || password.length < 6) {
      setError("Masukkan email valid dan password minimal 6 karakter");
      return;
    }
    if (isRegister && !displayName.trim()) {
      setError("Masukkan nama panggilanmu dulu");
      return;
    }

    setLoading(true);
    setError(null);
    try {
      if (isRegister) {
        const cleanName = displayName.trim().slice(0, 50);
        const cred = await createUserWithEmailAndPassword(auth, email.trim(), password);
        await updateProfile(cred.user, { displayName: cleanName });
        await ensureUserProfile(cred.user, cleanName);
      } else {
        const cred = await signInWithEmailAndPassword(auth, email.trim(), password);
        await ensureUserProfile(cred.user);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : "Autentikasi gagal, coba lagi");
    } finally {
      setLoading(false);
    }
  }

  async function handleGoogleSignIn() {
    if (!auth) {
      setError("Firebase Web belum dikonfigurasi di file .env");
      return;
    }
    setLoading(true);
    setError(null);
    try {
      // iOS standalone PWA can block popups; try popup first and gracefully fall back to redirect
      if (isStandalonePwa()) {
        try {
          const cred = await signInWithPopup(auth, googleProvider);
          await ensureUserProfile(cred.user);
          return;
        } catch {
          await signInWithRedirect(auth, googleProvider);
          return;
        }
      }
      const cred = await signInWithPopup(auth, googleProvider);
      await ensureUserProfile(cred.user);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Login Google dibatalkan atau gagal");
      setLoading(false);
    }
  }

  return (
    <main className="page-content page-content--centered fade-enter">
      <div className="stack-md">
        <div className="row-inline">
          <TwoDotHeartMark paired width={38} />
          <span style={{ fontSize: 16, fontWeight: 500 }}>CloseBy</span>
        </div>

        <h1 className="serif-display">
          Ruang kecil di layar utama untuk kamu dan dia
        </h1>
        <p className="text-body">
          Kirim foto harian, coretan tangan, mood, dan detak jantung dari jauh
        </p>
      </div>

      <section className="panel" aria-label="Autentikasi">
        <div className="row-between">
          <h2 className="section-title">{isRegister ? "Buat akun" : "Masuk"}</h2>
          <button
            type="button"
            className="btn btn--ghost"
            style={{ color: "var(--accent)", padding: "0 4px" }}
            disabled={loading}
            onClick={() => {
              setIsRegister((v) => !v);
              setError(null);
            }}
          >
            {isRegister ? "Sudah punya akun" : "Daftar baru"}
          </button>
        </div>

        <form className="stack-md" onSubmit={handleEmailSubmit}>
          {isRegister && (
            <label className="field">
              <span className="field-label">Nama panggilan</span>
              <input
                className="field-input"
                type="text"
                autoComplete="nickname"
                maxLength={50}
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                disabled={loading}
                required
              />
            </label>
          )}

          <label className="field">
            <span className="field-label">Email</span>
            <input
              className="field-input"
              type="email"
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              disabled={loading}
              required
            />
          </label>

          <label className="field">
            <span className="field-label">Password</span>
            <input
              className="field-input"
              type="password"
              autoComplete={isRegister ? "new-password" : "current-password"}
              minLength={6}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              disabled={loading}
              required
            />
          </label>

          {error && <p className="text-error">{error}</p>}

          <button type="submit" className="btn btn--primary btn--full" disabled={loading}>
            {loading ? <span className="spinner" /> : isRegister ? "Buat akun" : "Masuk"}
          </button>
        </form>

        <div className="row-inline">
          <hr className="divider" />
          <span className="mono-meta">atau</span>
          <hr className="divider" />
        </div>

        <button
          type="button"
          className="btn btn--secondary btn--full"
          disabled={loading}
          onClick={handleGoogleSignIn}
        >
          Lanjutkan dengan Google
        </button>
      </section>
    </main>
  );
}
