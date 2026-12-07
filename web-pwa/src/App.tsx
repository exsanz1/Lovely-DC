import { useCallback, useEffect, useRef, useState } from "react";
import {
  getRedirectResult,
  onAuthStateChanged,
  signOut,
  type User,
} from "firebase/auth";
import { auth, isFirebaseConfigured } from "./lib/firebase";
import { registerServiceWorker } from "./lib/push";
import {
  cleanupAfterPartnerLeft,
  ensureUserProfile,
  observeRecentMoments,
  observeRoom,
  observeUser,
} from "./lib/roomService";
import type { MomentHistoryItem, RoomData, UserProfile } from "./types";
import { AuthScreen } from "./screens/AuthScreen";
import { PairingScreen } from "./screens/PairingScreen";
import { HomeScreen } from "./screens/HomeScreen";
import { DoodleCanvasScreen } from "./screens/DoodleCanvasScreen";
import { SettingsScreen } from "./screens/SettingsScreen";
import { TwoDotHeartMark } from "./components/Marks";

type ActiveTab = "home" | "doodle" | "settings";

export function App() {
  const [authReady, setAuthReady] = useState(!isFirebaseConfigured);
  const [user, setUser] = useState<User | null>(null);
  const [myProfile, setMyProfile] = useState<UserProfile | null>(null);
  const [room, setRoom] = useState<RoomData | null>(null);
  const [partnerProfile, setPartnerProfile] = useState<UserProfile | null>(null);
  const [recentMoments, setRecentMoments] = useState<MomentHistoryItem[]>([]);
  const [activeTab, setActiveTab] = useState<ActiveTab>("home");
  const [partnerLeftNotice, setPartnerLeftNotice] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const showToast = useCallback((msg: string) => {
    setToast(msg);
    if (toastTimerRef.current) {
      window.clearTimeout(toastTimerRef.current);
    }
    toastTimerRef.current = window.setTimeout(() => {
      setToast(null);
    }, 3200);
  }, []);

  // Register Service Worker on mount
  useEffect(() => {
    registerServiceWorker();
  }, []);

  // Observe Firebase Auth state & complete redirect sign-in on iOS standalone PWA
  useEffect(() => {
    if (!auth) return;

    getRedirectResult(auth)
      .then((res) => {
        if (res?.user) {
          return ensureUserProfile(res.user);
        }
      })
      .catch(() => {});

    const unsub = onAuthStateChanged(auth, (nextUser) => {
      setUser(nextUser);
      setAuthReady(true);
      if (nextUser) {
        ensureUserProfile(nextUser).catch(() => {});
      } else {
        setMyProfile(null);
        setRoom(null);
        setPartnerProfile(null);
        setRecentMoments([]);
        setActiveTab("home");
      }
    });

    return () => unsub();
  }, []);

  // Observe current user's Firestore profile
  useEffect(() => {
    if (!user) return;
    return observeUser(user.uid, setMyProfile);
  }, [user]);

  // Observe active room document
  const roomId = myProfile?.roomId ?? null;
  useEffect(() => {
    if (!roomId) {
      setRoom(null);
      setRecentMoments([]);
      return;
    }
    const unsubRoom = observeRoom(roomId, setRoom);
    const unsubHistory = observeRecentMoments(roomId, setRecentMoments);
    return () => {
      unsubRoom();
      unsubHistory();
    };
  }, [roomId]);

  // Observe partner profile when 2 members are present
  const partnerUid =
    user && room && room.memberUids.length >= 2
      ? room.memberUids.find((id) => id !== user.uid) ?? null
      : null;

  useEffect(() => {
    if (!partnerUid) {
      setPartnerProfile(null);
      return;
    }
    return observeUser(partnerUid, setPartnerProfile);
  }, [partnerUid]);

  // Detect if partner unpaired and left a solo room behind
  useEffect(() => {
    if (!user || !room) return;
    if (
      room.memberUids.length === 1 &&
      room.memberUids[0] === user.uid &&
      !room.activeInviteCode
    ) {
      cleanupAfterPartnerLeft(user.uid, room.roomId).then(() => {
        setActiveTab("home");
        setPartnerLeftNotice("Pasangan telah memutuskan koneksi ruang");
      });
    }
  }, [user, room]);

  const handleSignOut = useCallback(async () => {
    if (!auth) return;
    await signOut(auth);
    showToast("Kamu sudah keluar");
  }, [showToast]);

  if (!isFirebaseConfigured) {
    return (
      <div className="app-shell">
        <main className="page-content page-content--centered">
          <div className="row-inline">
            <TwoDotHeartMark paired={false} width={38} />
            <span style={{ fontSize: 16, fontWeight: 500 }}>CloseBy</span>
          </div>
          <section className="panel">
            <h1 className="serif-header">Konfigurasi belum lengkap</h1>
            <p className="text-body">
              Salin file <span className="mono-meta">.env.example</span> menjadi{" "}
              <span className="mono-meta">.env</span> (atau isi Environment Variables di
              Cloudflare Pages) dengan nilai Firebase Web App, Cloudflare Worker URL, dan
              VAPID Public Key.
            </p>
          </section>
        </main>
      </div>
    );
  }

  if (!authReady) {
    return (
      <div className="app-shell">
        <main
          className="page-content page-content--centered"
          style={{ alignItems: "center" }}
        >
          <TwoDotHeartMark paired width={42} />
          <span className="spinner" style={{ color: "var(--accent)" }} />
        </main>
      </div>
    );
  }

  const isPaired = Boolean(user && room && room.memberUids.length >= 2);

  return (
    <div className="app-shell">
      {!user ? (
        <AuthScreen />
      ) : !isPaired || !room ? (
        <PairingScreen
          uid={user.uid}
          existingInviteCode={room?.activeInviteCode ?? null}
          partnerLeftNotice={partnerLeftNotice}
          onSignOut={handleSignOut}
          onToast={showToast}
        />
      ) : activeTab === "doodle" ? (
        <DoodleCanvasScreen
          uid={user.uid}
          roomId={room.roomId}
          onBack={() => setActiveTab("home")}
          onSent={() => setActiveTab("home")}
          onToast={showToast}
        />
      ) : activeTab === "settings" ? (
        <SettingsScreen
          user={user}
          myProfile={myProfile}
          partnerProfile={partnerProfile}
          room={room}
          onBack={() => setActiveTab("home")}
          onUnpaired={() => {
            setPartnerLeftNotice(null);
            setActiveTab("home");
          }}
          onSignOut={handleSignOut}
          onToast={showToast}
        />
      ) : (
        <HomeScreen
          uid={user.uid}
          partnerProfile={partnerProfile}
          room={room}
          recentMoments={recentMoments}
          onOpenDoodle={() => setActiveTab("doodle")}
          onOpenSettings={() => setActiveTab("settings")}
          onToast={showToast}
        />
      )}

      {toast && (
        <div className="toast" role="status" aria-live="polite">
          {toast}
        </div>
      )}
    </div>
  );
}
