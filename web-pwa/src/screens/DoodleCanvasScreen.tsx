import { useCallback, useEffect, useRef, useState, type PointerEvent } from "react";
import { ArrowLeft, Moon, Send, Sun, Trash2, Undo2 } from "lucide-react";
import { canvasToJpegBlob } from "../lib/imageUtils";
import { sendMoment } from "../lib/roomService";

interface DoodleCanvasScreenProps {
  uid: string;
  roomId: string;
  onBack: () => void;
  onSent: () => void;
  onToast: (msg: string) => void;
}

interface StrokePoint {
  x: number; // normalized 0..1
  y: number; // normalized 0..1
}

interface DoodleStroke {
  color: string;
  widthRatio: number;
  points: StrokePoint[];
}

const INK_PALETTE = [
  { hex: "#2D2124", label: "Kakao" },
  { hex: "#C84B66", label: "Beri" },
  { hex: "#EA7D6E", label: "Persik" },
  { hex: "#E5B84B", label: "Madu" },
  { hex: "#6BAE8A", label: "Matcha" },
  { hex: "#6B9FD4", label: "Langit" },
  { hex: "#A98BD1", label: "Lavender" },
  { hex: "#FFFFFF", label: "Putih" },
] as const;

const BRUSH_SIZES = [
  { label: "Tipis", ratio: 0.008 },
  { label: "Sedang", ratio: 0.016 },
  { label: "Tebal", ratio: 0.03 },
] as const;

const LIGHT_PAPER = "#FFF8F5";
const DARK_PAPER = "#1E181A";

function paintStrokes(
  ctx: CanvasRenderingContext2D,
  size: number,
  paperColor: string,
  strokes: DoodleStroke[],
) {
  ctx.fillStyle = paperColor;
  ctx.fillRect(0, 0, size, size);

  ctx.lineCap = "round";
  ctx.lineJoin = "round";

  for (const stroke of strokes) {
    if (stroke.points.length === 0) continue;
    const strokePx = Math.max(2, stroke.widthRatio * size);
    ctx.strokeStyle = stroke.color;
    ctx.fillStyle = stroke.color;
    ctx.lineWidth = strokePx;

    if (stroke.points.length === 1) {
      const p = stroke.points[0];
      ctx.beginPath();
      ctx.arc(p.x * size, p.y * size, strokePx / 2, 0, Math.PI * 2);
      ctx.fill();
      continue;
    }

    ctx.beginPath();
    ctx.moveTo(stroke.points[0].x * size, stroke.points[0].y * size);
    for (let i = 1; i < stroke.points.length - 1; i++) {
      const curr = stroke.points[i];
      const next = stroke.points[i + 1];
      const midX = ((curr.x + next.x) / 2) * size;
      const midY = ((curr.y + next.y) / 2) * size;
      ctx.quadraticCurveTo(curr.x * size, curr.y * size, midX, midY);
    }
    const last = stroke.points[stroke.points.length - 1];
    ctx.lineTo(last.x * size, last.y * size);
    ctx.stroke();
  }
}

export function DoodleCanvasScreen({
  uid,
  roomId,
  onBack,
  onSent,
  onToast,
}: DoodleCanvasScreenProps) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const strokesRef = useRef<DoodleStroke[]>([]);
  const activeStrokeRef = useRef<DoodleStroke | null>(null);
  const activePointerIdRef = useRef<number | null>(null);

  const [strokeCount, setStrokeCount] = useState(0);
  const [darkPaper, setDarkPaper] = useState(false);
  const [inkColor, setInkColor] = useState<string>(INK_PALETTE[0].hex);
  const [brushIndex, setBrushIndex] = useState(1);
  const [caption, setCaption] = useState("");
  const [sending, setSending] = useState(false);

  const paperColor = darkPaper ? DARK_PAPER : LIGHT_PAPER;

  const redraw = useCallback(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const all = activeStrokeRef.current
      ? [...strokesRef.current, activeStrokeRef.current]
      : strokesRef.current;

    paintStrokes(ctx, canvas.width, paperColor, all);
  }, [paperColor]);

  // Size canvas sharply for Retina/iPhone DPR and respond to container resize
  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;

    const syncCanvasSize = () => {
      const rect = canvas.getBoundingClientRect();
      if (rect.width <= 0) return;
      const dpr = Math.min(window.devicePixelRatio || 1, 2.5);
      const target = Math.round(rect.width * dpr);
      if (canvas.width !== target || canvas.height !== target) {
        canvas.width = target;
        canvas.height = target;
      }
      redraw();
    };

    syncCanvasSize();
    const observer = new ResizeObserver(syncCanvasSize);
    observer.observe(canvas);
    return () => observer.disconnect();
  }, [redraw]);

  // Prevent iOS Safari viewport scrolling/rubber-banding while finger draws on canvas
  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;

    const blockTouchScroll = (e: TouchEvent) => {
      e.preventDefault();
    };

    canvas.addEventListener("touchstart", blockTouchScroll, { passive: false });
    canvas.addEventListener("touchmove", blockTouchScroll, { passive: false });
    return () => {
      canvas.removeEventListener("touchstart", blockTouchScroll);
      canvas.removeEventListener("touchmove", blockTouchScroll);
    };
  }, []);

  useEffect(() => {
    redraw();
  }, [redraw]);

  function getNormalizedPoint(e: PointerEvent<HTMLCanvasElement>): StrokePoint {
    const canvas = canvasRef.current!;
    const rect = canvas.getBoundingClientRect();
    const x = Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width));
    const y = Math.min(1, Math.max(0, (e.clientY - rect.top) / rect.height));
    return { x, y };
  }

  function handlePointerDown(e: PointerEvent<HTMLCanvasElement>) {
    if (sending) return;
    if (activePointerIdRef.current !== null) return;
    e.preventDefault();

    activePointerIdRef.current = e.pointerId;
    e.currentTarget.setPointerCapture(e.pointerId);

    const point = getNormalizedPoint(e);
    activeStrokeRef.current = {
      color: inkColor,
      widthRatio: BRUSH_SIZES[brushIndex].ratio,
      points: [point],
    };
    redraw();
  }

  function handlePointerMove(e: PointerEvent<HTMLCanvasElement>) {
    if (activePointerIdRef.current !== e.pointerId || !activeStrokeRef.current) return;
    e.preventDefault();

    const point = getNormalizedPoint(e);
    const pts = activeStrokeRef.current.points;
    const prev = pts[pts.length - 1];
    // Skip micro jitter
    if (Math.hypot(point.x - prev.x, point.y - prev.y) < 0.002) return;

    pts.push(point);
    redraw();
  }

  function finishStroke(e: PointerEvent<HTMLCanvasElement>) {
    if (activePointerIdRef.current !== e.pointerId) return;
    if (e.currentTarget.hasPointerCapture(e.pointerId)) {
      e.currentTarget.releasePointerCapture(e.pointerId);
    }
    activePointerIdRef.current = null;

    if (activeStrokeRef.current) {
      strokesRef.current = [...strokesRef.current, activeStrokeRef.current];
      activeStrokeRef.current = null;
      setStrokeCount(strokesRef.current.length);
      redraw();
    }
  }

  function handleUndo() {
    if (strokesRef.current.length === 0) return;
    strokesRef.current = strokesRef.current.slice(0, -1);
    setStrokeCount(strokesRef.current.length);
    redraw();
  }

  function handleClear() {
    strokesRef.current = [];
    activeStrokeRef.current = null;
    setStrokeCount(0);
    redraw();
  }

  function handleTogglePaper() {
    const nextDark = !darkPaper;
    setDarkPaper(nextDark);
    if (nextDark && inkColor === "#2D2124") {
      setInkColor("#FFFFFF");
    } else if (!nextDark && inkColor === "#FFFFFF") {
      setInkColor("#2D2124");
    }
  }

  async function handleSendDoodle() {
    if (strokesRef.current.length === 0 || sending) return;

    setSending(true);
    try {
      const exportCanvas = document.createElement("canvas");
      exportCanvas.width = 800;
      exportCanvas.height = 800;
      const ctx = exportCanvas.getContext("2d");
      if (!ctx) throw new Error("Canvas export gagal");

      paintStrokes(ctx, 800, paperColor, strokesRef.current);
      const blob = await canvasToJpegBlob(exportCanvas, 0.84);
      await sendMoment(uid, roomId, "DOODLE", blob, caption);
      onToast("Coretan terkirim ke pasangan");
      onSent();
    } catch (err) {
      onToast(err instanceof Error ? err.message : "Gagal mengirim coretan");
    } finally {
      setSending(false);
    }
  }

  return (
    <>
      <header className="top-bar">
        <div className="top-bar-left">
          <button
            type="button"
            className="icon-btn"
            aria-label="Kembali"
            onClick={onBack}
            disabled={sending}
          >
            <ArrowLeft size={20} strokeWidth={1.6} />
          </button>
          <h1 className="serif-header">Coretan</h1>
        </div>

        <div className="top-bar-actions">
          <button
            type="button"
            className="icon-btn"
            aria-label={darkPaper ? "Kertas terang" : "Kertas gelap"}
            onClick={handleTogglePaper}
            disabled={sending}
          >
            {darkPaper ? <Sun size={18} strokeWidth={1.6} /> : <Moon size={18} strokeWidth={1.6} />}
          </button>
          <button
            type="button"
            className="icon-btn"
            aria-label="Urungkan"
            onClick={handleUndo}
            disabled={strokeCount === 0 || sending}
          >
            <Undo2 size={18} strokeWidth={1.6} />
          </button>
          <button
            type="button"
            className="icon-btn"
            aria-label="Bersihkan kanvas"
            onClick={handleClear}
            disabled={strokeCount === 0 || sending}
          >
            <Trash2 size={18} strokeWidth={1.6} />
          </button>
        </div>
      </header>

      <main className="page-content fade-enter" style={{ gap: "var(--space-5)" }}>
        <div className="doodle-sheet-wrap">
          <canvas
            ref={canvasRef}
            className="doodle-canvas"
            onPointerDown={handlePointerDown}
            onPointerMove={handlePointerMove}
            onPointerUp={finishStroke}
            onPointerCancel={finishStroke}
          />
        </div>

        {/* Ink Palette */}
        <div className="ink-row" role="radiogroup" aria-label="Pilih warna tinta">
          {INK_PALETTE.map((swatch) => {
            const active = inkColor === swatch.hex;
            return (
              <button
                key={swatch.hex}
                type="button"
                role="radio"
                aria-checked={active}
                aria-label={swatch.label}
                className={`ink-swatch-btn ${active ? "ink-swatch-btn--active" : ""}`}
                onClick={() => setInkColor(swatch.hex)}
                disabled={sending}
              >
                <span
                  className="ink-swatch-dot"
                  style={{ backgroundColor: swatch.hex }}
                />
              </button>
            );
          })}
        </div>

        {/* Brush Thickness Segmented Control */}
        <div className="segmented segmented--3" role="radiogroup" aria-label="Ketebalan kuas">
          {BRUSH_SIZES.map((brush, index) => (
            <button
              key={brush.label}
              type="button"
              role="radio"
              aria-checked={brushIndex === index}
              className={`segmented-item ${brushIndex === index ? "segmented-item--active" : ""}`}
              onClick={() => setBrushIndex(index)}
              disabled={sending}
            >
              {brush.label}
            </button>
          ))}
        </div>

        {/* Optional Caption */}
        <label className="field">
          <span className="field-label">Catatan singkat (opsional)</span>
          <input
            className="field-input"
            type="text"
            maxLength={40}
            placeholder="Tulis catatan kecil..."
            value={caption}
            onChange={(e) => setCaption(e.target.value.slice(0, 40))}
            disabled={sending}
          />
          <div className="field-helper">
            <span className="mono-meta">{caption.length}/40</span>
          </div>
        </label>

        <button
          type="button"
          className="btn btn--primary btn--full"
          disabled={strokeCount === 0 || sending}
          onClick={handleSendDoodle}
        >
          {sending ? (
            <span className="spinner" />
          ) : (
            <>
              <Send size={16} strokeWidth={1.6} />
              Kirim coretan
            </>
          )}
        </button>
      </main>
    </>
  );
}
